package main.java.com.insure.recovery;

//package com.insure.recovery;

import java.time.Instant;

public class Claim {
    public final String claimId;
    public final String policyNumber;
    public final int amount;
    public final String type;       // Accident, Theft, Health, Fire
    public final String priority;   // URGENT or NORMAL
    public final String csvTimestamp; // original ISO local
    public volatile int attempts = 0;
    public volatile ClaimStatus status = ClaimStatus.NEW;
    public final long enqueueTime = System.currentTimeMillis(); // for aging
    public final Instant created = Instant.now();

    public Claim(String claimId, String policyNumber, int amount, String type, String csvTimestamp, String priority) {
        this.claimId = claimId;
        this.policyNumber = policyNumber;
        this.amount = amount;
        this.type = type;
        this.csvTimestamp = csvTimestamp;
        this.priority = priority;
    }

    public boolean isUrgent() { return "URGENT".equalsIgnoreCase(priority); }
    public boolean isSuspicious() { return "Accident".equalsIgnoreCase(type) && amount >= 400000; }
}

