package main.java.com.insure.recovery;

//package com.insure.recovery;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.time.LocalDateTime;
import java.util.Random;

public class SampleDataGenerator {
    public static void main(String[] args) throws Exception {
        String[] types = {"Accident","Theft","Health","Fire"};
        String[] prios = {"URGENT","NORMAL"};
        Random r = new Random(42);
        try (BufferedWriter bw = new BufferedWriter(new FileWriter("claims.csv"))) {
            bw.write("ClaimID,PolicyNumber,ClaimAmount,ClaimType,Timestamp,PriorityFlag\n");
            int n = 300;
            for (int i=1;i<=n;i++){
                String id = "C" + String.format("%04d", i);
                String pol = "P" + (1000 + r.nextInt(60)); // ~60 distinct policies
                int amt = 20000 + r.nextInt(600000);
                String type = types[r.nextInt(types.length)];
                String ts = LocalDateTime.now().minusHours(r.nextInt(72)).toString();
                String pr = prios[r.nextInt(4)==0?0:1]; // ~25% urgent
                bw.write(String.join(",", id, pol, Integer.toString(amt), type, ts, pr));
                bw.write("\n");
                // introduce some duplicates
                if (r.nextInt(15)==0) {
                    bw.write(String.join(",", id, pol, Integer.toString(amt), type, ts, pr));
                    bw.write("\n");
                }
            }
        }
        System.out.println("claims.csv generated (300 rows with duplicates).");
    }
}

