package main.java.com.insure.recovery;
//package com.insure.recovery;

import java.time.Instant;

public class Utils {
    public static Claim parseCsvLine(String line) {
        String[] p = line.split(",", -1);
        return new Claim(p[0].trim(), p[1].trim(), Integer.parseInt(p[2].trim()),
                p[3].trim(), p[4].trim(), p[5].trim());
    }

    public static ClaimEvent ev(String id, String thread, ClaimStatus prev, ClaimStatus next, int attempt, String note) {
        return new ClaimEvent(Instant.now(), id, thread, prev, next, attempt, note);
    }
}

