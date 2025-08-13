package main.java.com.insure.recovery;

//package com.insure.recovery;

import java.util.Map;
import java.util.concurrent.*;

public class Scheduler implements AutoCloseable {
    private final Map<String, PolicyQueue> mailboxes = new ConcurrentHashMap<>();
    private final FairReadyQueue ready;
    private final BlockingQueue<Claim> backlog;
    private final ExecutorService dispatcher;
    private volatile boolean running = true;

    public Scheduler(BlockingQueue<Claim> backlog, FairReadyQueue ready) {
        this.backlog = backlog; this.ready = ready;
        this.dispatcher = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "scheduler");
            t.setDaemon(true); return t;
        });
        dispatcher.submit(this::run);
    }

    private void run() {
        try {
            while (running || !backlog.isEmpty()) {
                Claim c = backlog.poll(200, TimeUnit.MILLISECONDS);
                if (c == null) continue;
                PolicyQueue pq = mailboxes.computeIfAbsent(c.policyNumber, k -> new PolicyQueue());
                pq.enqueue(c);
                // If nobody processing this policy, expose the head to ready-queue
                Claim head = pq.takeHeadAndMarkBusy();
                if (head != null) {
                    ready.offer(new FairReadyQueue.PolicyTask(c.policyNumber, head));
                }
            }
        } catch (InterruptedException ignored) {}
    }

    /** Called by Worker when it finishes a claim; may requeue head or advance to next. */
    public void onCompletion(String policy, boolean requeueHead, Claim head) {
        PolicyQueue pq = mailboxes.get(policy);
        if (pq == null) return;
        Claim next = pq.onCompletion(requeueHead, head);
        if (next != null) {
            Claim head2 = pq.takeHeadAndMarkBusy();
            if (head2 != null) {
                ready.offer(new FairReadyQueue.PolicyTask(policy, head2));
            }
        } else {
            // empty policy — cleanup to avoid leak
            if (pq.isEmpty()) mailboxes.remove(policy, pq);
        }
    }

    public boolean isDrained() {
        return backlog.isEmpty() && mailboxes.values().stream().allMatch(pq -> pq.isEmpty() && !pq.isInProgress());
    }

    @Override public void close() {
        running = false;
        dispatcher.shutdownNow();
    }
}

