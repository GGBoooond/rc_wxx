package com.rcwxx.notification.domain;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public class NotificationRequest {
    private final String id;
    private final String supplierId;
    private final String businessReferenceId;
    private final String targetUrl;
    private final String method;
    private final Map<String, String> headers;
    private final String body;
    private DeliveryStatus status;
    private final Instant createdAt;
    private Instant updatedAt;
    private Instant nextAttemptAt;
    private Instant lastAttemptAt;
    private int attemptCount;
    private final int maxAttempts;
    private Instant retryDeadlineAt;
    private final int retryDelaySeconds;
    private String latestFailureReason;

    public NotificationRequest(
            String id,
            String supplierId,
            String businessReferenceId,
            String targetUrl,
            String method,
            Map<String, String> headers,
            String body,
            DeliveryStatus status,
            Instant createdAt,
            Instant updatedAt,
            Instant nextAttemptAt,
            Instant lastAttemptAt,
            int attemptCount,
            int maxAttempts,
            Instant retryDeadlineAt,
            int retryDelaySeconds,
            String latestFailureReason) {
        this.id = Objects.requireNonNull(id, "id");
        this.supplierId = supplierId;
        this.businessReferenceId = businessReferenceId;
        this.targetUrl = targetUrl;
        this.method = method;
        this.headers = new LinkedHashMap<>(headers == null ? new LinkedHashMap<String, String>() : headers);
        this.body = body;
        this.status = Objects.requireNonNull(status, "status");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        this.nextAttemptAt = nextAttemptAt;
        this.lastAttemptAt = lastAttemptAt;
        this.attemptCount = attemptCount;
        this.maxAttempts = maxAttempts;
        this.retryDeadlineAt = retryDeadlineAt;
        this.retryDelaySeconds = retryDelaySeconds;
        this.latestFailureReason = latestFailureReason;
    }

    public String id() {
        return id;
    }

    public String supplierId() {
        return supplierId;
    }

    public String businessReferenceId() {
        return businessReferenceId;
    }

    public String targetUrl() {
        return targetUrl;
    }

    public String method() {
        return method;
    }

    public Map<String, String> headers() {
        return new LinkedHashMap<>(headers);
    }

    public String body() {
        return body;
    }

    public DeliveryStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Instant nextAttemptAt() {
        return nextAttemptAt;
    }

    public Instant lastAttemptAt() {
        return lastAttemptAt;
    }

    public int attemptCount() {
        return attemptCount;
    }

    public int maxAttempts() {
        return maxAttempts;
    }

    public Instant retryDeadlineAt() {
        return retryDeadlineAt;
    }

    public int retryDelaySeconds() {
        return retryDelaySeconds;
    }

    public String latestFailureReason() {
        return latestFailureReason;
    }

    public void markPending(Instant now) {
        this.status = DeliveryStatus.PENDING;
        this.updatedAt = now;
        this.nextAttemptAt = now;
    }

    public void markDelivering(Instant now) {
        this.status = DeliveryStatus.DELIVERING;
        this.updatedAt = now;
        this.lastAttemptAt = now;
    }

    public void markDelivered(Instant now) {
        this.status = DeliveryStatus.DELIVERED;
        this.updatedAt = now;
        this.lastAttemptAt = now;
        this.attemptCount++;
        this.nextAttemptAt = null;
        this.latestFailureReason = null;
    }

    public void markRetryableFailure(Instant now, String reason, Instant nextAttemptAt) {
        this.status = DeliveryStatus.PENDING;
        this.updatedAt = now;
        this.lastAttemptAt = now;
        this.attemptCount++;
        this.latestFailureReason = reason;
        this.nextAttemptAt = nextAttemptAt;
    }

    public void markFinalFailure(Instant now, String reason) {
        this.status = DeliveryStatus.FINAL_FAILED;
        this.updatedAt = now;
        this.lastAttemptAt = now;
        this.attemptCount++;
        this.latestFailureReason = reason;
        this.nextAttemptAt = null;
    }

    public void markManuallyHandled(Instant now) {
        this.status = DeliveryStatus.MANUALLY_HANDLED;
        this.updatedAt = now;
        this.nextAttemptAt = null;
    }

    public void markManualRetry(Instant now) {
        this.status = DeliveryStatus.PENDING;
        this.updatedAt = now;
        this.nextAttemptAt = now;
    }

    public boolean isPastRetryDeadline(Instant now) {
        return retryDeadlineAt != null && !now.isBefore(retryDeadlineAt);
    }

    public boolean hasReachedAttemptLimit() {
        return attemptCount >= maxAttempts;
    }
}
