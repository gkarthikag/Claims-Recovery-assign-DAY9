package main.java.com.insure.recovery;

//package com.insure.recovery;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Fair two-lane queue: urgent lane and normal lane with starvation protection via burst limit. */
public class FairReadyQueue {
    public static class PolicyTask {
        public final String policy;
        public final Claim claim;
        public PolicyTask(String policy, Claim claim) { this.policy = policy; this.claim = claim; }
    }

    private final BlockingQueue<PolicyTask> urgent = new LinkedBlockingQueue<>();
    private final BlockingQueue<PolicyTask> normal = new LinkedBlockingQueue<>();
    private final int urgentBurst;
    private final AtomicInteger urgentStreak = new AtomicInteger(0);

    public FairReadyQueue(int urgentBurst) {
        this.urgentBurst = Math.max(1, urgentBurst);
    }

    public void offer(PolicyTask t) {
        if (t.claim.isUrgent()) urgent.offer(t); else normal.offer(t);
    }

    public PolicyTask take() throws InterruptedException {
        while (true) {
            // If we reached burst limit and a normal task exists, take from normal to avoid starvation
            if (urgentStreak.get() >= urgentBurst && !normal.isEmpty()) {
                PolicyTask t = normal.poll();
                if (t != null) { urgentStreak.set(0); return t; }
            }
            PolicyTask u = urgent.poll();
            if (u != null) { urgentStreak.incrementAndGet(); return u; }
            // No urgent right now, try normal
            PolicyTask n = normal.poll(200, TimeUnit.MILLISECONDS);
            if (n != null) { urgentStreak.set(0); return n; }
            // loop
        }
    }
}

