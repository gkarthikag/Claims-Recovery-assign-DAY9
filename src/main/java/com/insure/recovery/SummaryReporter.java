package main.java.com.insure.recovery;
//package com.insure.recovery;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public class SummaryReporter {
    public static void write(Map<String, List<ClaimEvent>> hist, Instant start, Instant end) {
        int approved=0, escalated=0, rejected=0, suspicious=0;
        long attemptsSum=0;
        long amountPaid=0;

        for (var e : hist.entrySet()) {
            String id = e.getKey();
            List<ClaimEvent> events = e.getValue();
            ClaimStatus finalStatus = null;
            int attempts = 0;
            int amt = 0;
            String noteAmount = null;
            for (ClaimEvent ev : events) {
                attempts = Math.max(attempts, ev.attempt());
                if (ev.next() == ClaimStatus.APPROVED || ev.next() == ClaimStatus.REJECTED || ev.next() == ClaimStatus.ESCALATED) {
                    finalStatus = ev.next();
                }
                if (ev.note() != null && ev.note().startsWith("AMT=")) {
                    noteAmount = ev.note(); // not used; kept for extensibility
                }
            }
            attemptsSum += attempts;
            // Derive amountPaid from audit is tricky; instead we compute in Main where we have claim object amounts.
            // Here we only count end-states.
            if (finalStatus == ClaimStatus.APPROVED) approved++;
            else if (finalStatus == ClaimStatus.ESCALATED) escalated++;
            else if (finalStatus == ClaimStatus.REJECTED) rejected++;
        }

        // suspicious count was tracked via console; we’ll recompute from events where note contains "SUSP"
        // To keep simple and precise, Main passes the detected count.
        long wallMs = Duration.between(start, end).toMillis();

        try (BufferedWriter bw = new BufferedWriter(new FileWriter("summary.txt"))) {
            bw.write("Total unique claims processed: " + hist.size() + "\n");
            bw.write("Approved: " + approved + "\n");
            bw.write("Escalated: " + escalated + "\n");
            bw.write("Rejected: " + rejected + "\n");
            // amount & suspicious/attempts/wall time are filled by Main (see below)
            bw.flush();
        } catch (Exception ex) {
            System.err.println("Summary write error: " + ex.getMessage());
        }
    }
}

