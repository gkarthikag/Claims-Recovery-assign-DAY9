package main.java.com.insure.recovery;

//package com.insure.recovery;

//import com.insure.recovery.ExternalCheckService.Result;

import java.time.Instant;
import java.util.concurrent.TimeoutException;

import static main.java.com.insure.recovery.ExternalCheckService.Result.*;

public class Worker implements Runnable {
    private final String name;
    private final FairReadyQueue ready;
    private final Scheduler scheduler;
    private final ExternalCheckService external;
    private final AuditLogger logger;
    private final IdempotencyStore idem;
    private final long timeoutMs;
    private final int retryLimit;

    public Worker(int idx, FairReadyQueue ready, Scheduler scheduler, ExternalCheckService external,
                  AuditLogger logger, IdempotencyStore idem, long timeoutMs, int retryLimit) {
        this.name = "worker-" + idx;
        this.ready = ready; this.scheduler = scheduler; this.external = external;
        this.logger = logger; this.idem = idem; this.timeoutMs = timeoutMs; this.retryLimit = retryLimit;
    }

    @Override public void run() {
        Thread.currentThread().setName(name);
        while (!Thread.currentThread().isInterrupted()) {
            FairReadyQueue.PolicyTask task;
            try { task = ready.take(); } catch (InterruptedException e) { break; }
            Claim c = task.claim;
            // Drop if another successful processing happened already (idempotency)
            if (idem.isProcessed(c.claimId)) {
                scheduler.onCompletion(task.policy, false, c);
                continue;
            }
            ClaimStatus prev = c.status;
            c.status = ClaimStatus.IN_PROGRESS;
            logger.log(new ClaimEvent(Instant.now(), c.claimId, name, prev, c.status, c.attempts, "picked"));

            boolean requeue = false;
            try {
                c.attempts++;
                ExternalCheckService.Result r = external.check(c, timeoutMs);
                switch (r) {
                    case SUCCESS -> {
                        c.status = ClaimStatus.APPROVED;
                        idem.update(c.claimId, c.status);
                        logger.log(new ClaimEvent(Instant.now(), c.claimId, name, ClaimStatus.IN_PROGRESS, c.status, c.attempts, "approved"));
                    }
                    case PERMANENT_FAIL -> {
                        c.status = ClaimStatus.REJECTED;
                        idem.update(c.claimId, c.status);
                        logger.log(new ClaimEvent(Instant.now(), c.claimId, name, ClaimStatus.IN_PROGRESS, c.status, c.attempts, "permanent-fail"));
                    }
                    case TRANSIENT_FAIL -> {
                        if (c.attempts <= retryLimit) {
                            requeue = true;
                            logger.log(new ClaimEvent(Instant.now(), c.claimId, name, ClaimStatus.IN_PROGRESS, ClaimStatus.NEW, c.attempts, "transient-retry"));
                            c.status = ClaimStatus.NEW;
                        } else {
                            c.status = ClaimStatus.ESCALATED;
                            idem.update(c.claimId, c.status);
                            logger.log(new ClaimEvent(Instant.now(), c.claimId, name, ClaimStatus.IN_PROGRESS, c.status, c.attempts, "retries-exhausted"));
                        }
                    }
                }
            } catch (TimeoutException te) {
                if (c.attempts <= retryLimit) {
                    requeue = true;
                    logger.log(new ClaimEvent(Instant.now(), c.claimId, name, ClaimStatus.IN_PROGRESS, ClaimStatus.NEW, c.attempts, "timeout-retry"));
                    c.status = ClaimStatus.NEW;
                } else {
                    c.status = ClaimStatus.ESCALATED;
                    idem.update(c.claimId, c.status);
                    logger.log(new ClaimEvent(Instant.now(), c.claimId, name, ClaimStatus.IN_PROGRESS, c.status, c.attempts, "timeout-exhausted"));
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            } catch (Exception ex) {
                // Defensive: treat unexpected as transient
                if (c.attempts <= retryLimit) {
                    requeue = true;
                    logger.log(new ClaimEvent(Instant.now(), c.claimId, name, ClaimStatus.IN_PROGRESS, ClaimStatus.NEW, c.attempts, "unexpected-retry:"+ex.getMessage()));
                    c.status = ClaimStatus.NEW;
                } else {
                    c.status = ClaimStatus.ESCALATED;
                    idem.update(c.claimId, c.status);
                    logger.log(new ClaimEvent(Instant.now(), c.claimId, name, ClaimStatus.IN_PROGRESS, c.status, c.attempts, "unexpected-exhausted"));
                }
            } finally {
                scheduler.onCompletion(task.policy, requeue, c);
            }
        }
    }
}

