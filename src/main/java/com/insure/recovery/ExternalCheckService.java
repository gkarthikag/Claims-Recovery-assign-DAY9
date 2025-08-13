package main.java.com.insure.recovery;

//package com.insure.recovery;

import java.util.Random;
import java.util.concurrent.*;

public class ExternalCheckService implements AutoCloseable {
    private final ExecutorService single = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "external-check");
        t.setDaemon(true); return t;
    });
    private final Random rnd = new Random();

    enum Result { SUCCESS, TRANSIENT_FAIL, PERMANENT_FAIL }

    public Result check(Claim c, long timeoutMs) throws TimeoutException, InterruptedException {
        Future<Result> f = single.submit(() -> {
            // Simulate variable latency and outcomes
            Thread.sleep(200 + rnd.nextInt(1200)); // 200..1400ms
            int x = rnd.nextInt(100);
            if (x < 65) return Result.SUCCESS;        // 65% success
            if (x < 90) return Result.TRANSIENT_FAIL; // 25% transient
            return Result.PERMANENT_FAIL;             // 10% permanent
        });
        try {
            return f.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException te) {
            f.cancel(true);
            throw te;
        } catch (ExecutionException ee) {
            // Treat unexpected exception as transient
            return Result.TRANSIENT_FAIL;
        }
    }

    @Override public void close() { single.shutdownNow(); }
}

