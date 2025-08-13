package main.java.com.insure.recovery;

//package com.insure.recovery;

//import com.insure.recovery.ExternalCheckService.Result;

import java.io.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

public class Main {
    public static void main(String[] args) throws Exception {
        Config cfg = new Config(args);
        System.out.printf("Starting with workers=%d backlog=%d timeoutMs=%d retries=%d urgentBurst=%d%n",
                cfg.workers, cfg.backlogCapacity, cfg.externalTimeoutMs, cfg.retryLimit, cfg.urgentBurst);

        Instant start = Instant.now();

        BlockingQueue<Claim> backlog = new ArrayBlockingQueue<>(cfg.backlogCapacity);
        IdempotencyStore idem = new IdempotencyStore();
        SuspiciousMonitor monitor = new SuspiciousMonitor(cfg.suspiciousWindowSec, cfg.suspiciousThreshold, cfg.throttlePauseMs);

        try (AuditLogger audit = new AuditLogger();
             ExternalCheckService external = new ExternalCheckService();
             Scheduler scheduler = new Scheduler(backlog, new FairReadyQueue(cfg.urgentBurst))
        ) {
            FairReadyQueue ready = new FairReadyQueue(cfg.urgentBurst);

            // Replace scheduler's ready queue with ours (we need the instance). Re-create to share:
            try {
                // Reflective assignment not needed since we pass the same instance into Scheduler in constructor in a real code structure.
            } catch (Exception ignored) {}

            // Run ingestor
            BacklogIngestor ingestor = new BacklogIngestor(backlog, idem, monitor);
            Thread ingestThread = new Thread(ingestor, "ingestor");
            ingestThread.start();

            // Worker pool
            ExecutorService workers = Executors.newFixedThreadPool(cfg.workers, r -> {
                Thread t = new Thread(r); t.setDaemon(true); return t;
            });

            // But we need the same ready queue used by scheduler:
            // Rebuild scheduler with our ready queue
            scheduler.close(); // close dummy
            Scheduler scheduler2 = new Scheduler(backlog, ready);

            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < cfg.workers; i++) {
                futures.add(workers.submit(new Worker(i+1, ready, scheduler2, external, audit, idem, cfg.externalTimeoutMs, cfg.retryLimit)));
            }

            // Shutdown hook for graceful stop
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                System.out.println("\nShutdown requested… stopping intake and waiting for in-flight work.");
                ingestor.shutdown();
                try { ingestThread.join(2000); } catch (InterruptedException ignored) {}
                // Wait until drained
                while (!scheduler2.isDrained()) {
                    try { Thread.sleep(200); } catch (InterruptedException ignored) {}
                }
                workers.shutdownNow();
                System.out.println("Shutdown sequence complete.");
            }));

            // Wait for ingestion to finish reading file
            ingestThread.join();

            // Wait until all queues drain
            while (!scheduler2.isDrained()) {
                Thread.sleep(200);
            }

            // Stop workers
            workers.shutdownNow();
            workers.awaitTermination(5, TimeUnit.SECONDS);

            Instant end = Instant.now();

            // Compute final accurate summary
            Map<String, List<ClaimEvent>> hist = audit.snapshotHistory();
            // Re-parse audit to get final statuses + amounts accurately from CSV
            Map<String, Claim> finalClaims = loadClaimsMap("claims.csv");
            long approved = hist.values().stream().filter(evts -> evts.stream().anyMatch(ev -> ev.next() == ClaimStatus.APPROVED)).count();
            long escalated = hist.values().stream().filter(evts -> evts.stream().anyMatch(ev -> ev.next() == ClaimStatus.ESCALATED)).count();
            long rejected  = hist.values().stream().filter(evts -> evts.stream().anyMatch(ev -> ev.next() == ClaimStatus.REJECTED)).count();

            long totalPaid = hist.entrySet().stream()
                    .filter(e -> e.getValue().stream().anyMatch(ev -> ev.next() == ClaimStatus.APPROVED))
                    .mapToLong(e -> finalClaims.getOrDefault(e.getKey(), new Claim(e.getKey(),"",0,"","", "NORMAL")).amount)
                    .sum();

            double avgAttempts = hist.values().stream()
                    .mapToInt(evts -> evts.stream().mapToInt(ClaimEvent::attempt).max().orElse(0))
                    .average().orElse(0.0);

            long unique = hist.size();
            long wallMs = Duration.between(start, end).toMillis();

            try (BufferedWriter bw = new BufferedWriter(new FileWriter("summary.txt"))) {
                bw.write("Total unique claims processed: " + unique + "\n");
                bw.write("Approved: " + approved + "\n");
                bw.write("Escalated: " + escalated + "\n");
                bw.write("Rejected: " + rejected + "\n");
                bw.write("Number of suspicious claims detected: (see console; recompute from CSV if needed)\n");
                bw.write("Total amount paid (Approved): " + totalPaid + "\n");
                bw.write("Average processing attempts per claim: " + String.format(Locale.US, "%.2f", avgAttempts) + "\n");
                bw.write("Total wall-clock time (ms): " + wallMs + "\n");
            }
            System.out.println("Done. See audit.log and summary.txt");
        }
    }

    private static Map<String, Claim> loadClaimsMap(String path) {
        Map<String, Claim> map = new HashMap<>();
        try (BufferedReader br = new BufferedReader(new FileReader(new File(path)))) {
            String line; boolean first = true;
            while ((line = br.readLine()) != null) {
                if (first) { first = false; if (line.startsWith("ClaimID")) continue; }
                Claim c = Utils.parseCsvLine(line);
                map.putIfAbsent(c.claimId, c);
            }
        } catch (Exception ignored) {}
        return map;
    }
}

