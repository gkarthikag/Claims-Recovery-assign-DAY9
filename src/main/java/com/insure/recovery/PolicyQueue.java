package main.java.com.insure.recovery;

//package com.insure.recovery;

import java.util.ArrayDeque;
import java.util.Deque;

public class PolicyQueue {
    private final Deque<Claim> urgent = new ArrayDeque<>();
    private final Deque<Claim> normal = new ArrayDeque<>();
    private boolean inProgress = false;

    public synchronized void enqueue(Claim c) {
        if (c.isUrgent()) urgent.addLast(c); else normal.addLast(c);
    }

    public synchronized boolean isEmpty() { return urgent.isEmpty() && normal.isEmpty(); }

    public synchronized boolean isInProgress() { return inProgress; }

    public synchronized Claim peekHead() {
        Claim head = urgent.peekFirst();
        return (head != null) ? head : normal.peekFirst();
    }

    /** Called when scheduler is about to hand out a task for this policy. */
    public synchronized Claim takeHeadAndMarkBusy() {
        if (inProgress) return null;
        Claim head = urgent.pollFirst();
        if (head == null) head = normal.pollFirst();
        if (head != null) { inProgress = true; }
        return head;
    }

    /** After completion, either requeue (at head) or release and expose next head. */
    public synchronized Claim onCompletion(boolean requeueHead, Claim head) {
        if (requeueHead) {
            // Put back at head preserving per-policy order semantics
            if (head.isUrgent()) urgent.addFirst(head); else normal.addFirst(head);
        }
        inProgress = false;
        // Return next head if exists, without marking busy (scheduler will)
        return peekHead();
    }
}

