package main.java.com.insure.recovery;
//package com.insure.recovery;

import java.time.Instant;

public record ClaimEvent(
        Instant ts,
        String claimId,
        String thread,
        ClaimStatus prev,
        ClaimStatus next,
        int attempt,
        String note
) {}

