package main.java.com.insure.recovery;

//package com.insure.recovery;

import java.io.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

public class AuditLogger implements AutoCloseable {
    private final BlockingQueue<String> queue = new LinkedBlockingQueue<>();
    private final Thread writerThread;
    private volatile boolean running = true;

    private final ConcurrentMap<String, CopyOnWriteArrayList<ClaimEvent>> history = new ConcurrentHashMap<>();
    private final File file = new File("audit.log");
    private final DateTimeFormatter fmt = DateTimeFormatter.ISO_INSTANT;

    public AuditLogger() {
        writerThread = new Thread(this::run, "audit-writer");
        writerThread.setDaemon(true);
        writerThread.start();
    }

    public void log(ClaimEvent ev) {
        history.computeIfAbsent(ev.claimId(), k -> new CopyOnWriteArrayList<>()).add(ev);
        String line = String.format("%s | %s | %s | %s -> %s | attempt=%d | %s%n",
                fmt.format(ev.ts()), ev.claimId(), ev.thread(), ev.prev(), ev.next(), ev.attempt(), ev.note());
        queue.offer(line);
    }

    private void run() {
        try (FileOutputStream fos = new FileOutputStream(file, true);
             OutputStreamWriter osw = new OutputStreamWriter(fos);
             BufferedWriter bw = new BufferedWriter(osw)) {
            while (running || !queue.isEmpty()) {
                String line = queue.poll(200, TimeUnit.MILLISECONDS);
                if (line != null) bw.write(line);
                if (line != null && queue.isEmpty()) bw.flush();
            }
            while (!queue.isEmpty()) { bw.write(queue.poll()); }
            bw.flush();
        } catch (Exception e) {
            System.err.println("AuditLogger error: " + e.getMessage());
        }
    }

    public Map<String, List<ClaimEvent>> snapshotHistory() {
        return Map.copyOf(history);
    }

    @Override public void close() {
        running = false;
        try { writerThread.join(1000); } catch (InterruptedException ignored) {}
    }
}

