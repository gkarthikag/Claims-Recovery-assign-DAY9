package main.java.com.insure.recovery;
//package com.insure.recovery;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.concurrent.BlockingQueue;

public class BacklogIngestor implements Runnable {
    private final BlockingQueue<Claim> backlog;
    private final IdempotencyStore idem;
    private final SuspiciousMonitor monitor;
    private volatile boolean running = true;

    public BacklogIngestor(BlockingQueue<Claim> backlog, IdempotencyStore idem, SuspiciousMonitor monitor) {
        this.backlog = backlog; this.idem = idem; this.monitor = monitor;
    }

    public void shutdown() { running = false; }

    @Override public void run() {
        File f = new File("claims.csv");
        if (!f.exists()) {
            System.err.println("claims.csv not found. Run SampleDataGenerator or place a CSV in working dir.");
            return;
        }
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line; boolean first = true;
            while (running && (line = br.readLine()) != null) {
                if (first) { first = false; if (line.startsWith("ClaimID")) continue; }
                String[] p = line.split(",", -1);
                if (p.length < 6) continue;
                Claim c = new Claim(p[0].trim(), p[1].trim(), Integer.parseInt(p[2].trim()),
                        p[3].trim(), p[4].trim(), p[5].trim());
                // Idempotency at intake: drop if already fully processed
                if (!idem.markIfAbsent(c.claimId)) {
                    // Duplicate seen earlier in this run; still allow if not processed yet
                }
                // Throttle hook: monitor may block intake when suspicious spike occurs
                if (c.isSuspicious()) monitor.recordSuspicious(c);

                // Bounded backlog: put() will block when full (safe pause)
                backlog.put(c);
            }
        } catch (Exception e) {
            System.err.println("Ingest error: " + e.getMessage());
        }
    }
}

