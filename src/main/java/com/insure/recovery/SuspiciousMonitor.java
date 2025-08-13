package main.java.com.insure.recovery;
//package com.insure.recovery;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class SuspiciousMonitor {
    private final Deque<Long> recent = new ArrayDeque<>();
    private final int windowSec;
    private final int threshold;
    private final long pauseMs;
    private final AtomicBoolean pausing = new AtomicBoolean(false);

    public SuspiciousMonitor(int windowSec, int threshold, long pauseMs) {
        this.windowSec = windowSec; this.threshold = threshold; this.pauseMs = pauseMs;
    }

    public void recordSuspicious(Claim c) throws InterruptedException {
        long now = System.currentTimeMillis();
        synchronized (recent) {
            recent.addLast(now);
            while (!recent.isEmpty() && now - recent.peekFirst() > TimeUnit.SECONDS.toMillis(windowSec)) {
                recent.removeFirst();
            }
            System.out.printf("[%s] SUSPICIOUS: %s policy=%s amount=%d type=%s%n",
                    Instant.now(), c.claimId, c.policyNumber, c.amount, c.type);
            if (!pausing.get() && recent.size() > threshold) {
                pausing.set(true);
                // Pause intake (sleep on this thread). Workers continue.
                System.out.printf("[%s] THROTTLE: intake paused for %d ms due to suspicious spike%n",
                        Instant.now(), pauseMs);
                // Release lock before sleeping to allow more processing to drain
            }
        }
        if (pausing.get()) {
            Thread.sleep(pauseMs);
            pausing.set(false);
            System.out.printf("[%s] THROTTLE: intake resumed%n", Instant.now());
        }
    }
}

