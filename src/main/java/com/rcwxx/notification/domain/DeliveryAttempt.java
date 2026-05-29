package com.rcwxx.notification.domain;

import java.time.Instant;
import java.util.Objects;

public class DeliveryAttempt {
    private final String id;
    private final String notificationId;
    private final int attemptNumber;
    private final Instant startedAt;
    private final Instant finishedAt;
    private final String outcome;
    private final Integer responseStatus;
    private final String failureReason;

    public DeliveryAttempt(
            String id,
            String notificationId,
            int attemptNumber,
            Instant startedAt,
            Instant finishedAt,
            String outcome,
            Integer responseStatus,
            String failureReason) {
        this.id = Objects.requireNonNull(id, "id");
        this.notificationId = Objects.requireNonNull(notificationId, "notificationId");
        this.attemptNumber = attemptNumber;
        this.startedAt = Objects.requireNonNull(startedAt, "startedAt");
        this.finishedAt = finishedAt;
        this.outcome = Objects.requireNonNull(outcome, "outcome");
        this.responseStatus = responseStatus;
        this.failureReason = failureReason;
    }

    public String id() {
        return id;
    }

    public String notificationId() {
        return notificationId;
    }

    public int attemptNumber() {
        return attemptNumber;
    }

    public Instant startedAt() {
        return startedAt;
    }

    public Instant finishedAt() {
        return finishedAt;
    }

    public String outcome() {
        return outcome;
    }

    public Integer responseStatus() {
        return responseStatus;
    }

    public String failureReason() {
        return failureReason;
    }
}
