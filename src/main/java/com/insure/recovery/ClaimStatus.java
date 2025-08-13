package main.java.com.insure.recovery;

//insure.recovery;

public enum ClaimStatus {
    NEW,          // enqueued
    IN_PROGRESS,  // picked by a worker
    APPROVED,     // external check success
    ESCALATED,    // retries exhausted (transient)
    REJECTED      // permanent failure
}

