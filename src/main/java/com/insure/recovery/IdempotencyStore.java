package main.java.com.insure.recovery;

//package com.insure.recovery;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public class IdempotencyStore {
    private final ConcurrentMap<String, ClaimStatus> done = new ConcurrentHashMap<>();

    public boolean markIfAbsent(String claimId) {
        return done.putIfAbsent(claimId, ClaimStatus.NEW) == null;
    }

    public void update(String claimId, ClaimStatus status) {
        done.put(claimId, status);
    }

    public boolean isProcessed(String claimId) {
        ClaimStatus s = done.get(claimId);
        return s == ClaimStatus.APPROVED || s == ClaimStatus.REJECTED || s == ClaimStatus.ESCALATED;
    }
}

