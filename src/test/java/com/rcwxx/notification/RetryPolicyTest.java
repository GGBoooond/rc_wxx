package com.rcwxx.notification;

import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.service.RetryPolicy;

import java.time.Instant;

public class RetryPolicyTest {
    public static void main(String[] args) throws Exception {
        RetryPolicy policy = new RetryPolicy();
        Instant createdAt = Instant.parse("2026-05-29T08:00:00Z");
        Instant deadline = createdAt.plusSeconds(24 * 3600);

        NotificationRequest lastAttempt = new NotificationRequest(
                "n-1", "crm", "ref-1", "http://example.test/notify", "POST",
                null, "{}", com.rcwxx.notification.domain.DeliveryStatus.PENDING,
                createdAt, createdAt, createdAt, null, 9, 10, deadline, 30, "failed");
        assert policy.isLastAllowedAttempt(lastAttempt, createdAt);

        NotificationRequest beforeDeadline = new NotificationRequest(
                "n-2", "crm", "ref-2", "http://example.test/notify", "POST",
                null, "{}", com.rcwxx.notification.domain.DeliveryStatus.PENDING,
                createdAt, createdAt, createdAt, null, 1, 10, deadline, 30, "failed");
        assert !policy.isLastAllowedAttempt(beforeDeadline, createdAt);

        NotificationRequest pastDeadline = new NotificationRequest(
                "n-3", "crm", "ref-3", "http://example.test/notify", "POST",
                null, "{}", com.rcwxx.notification.domain.DeliveryStatus.PENDING,
                createdAt, createdAt, createdAt, null, 1, 10, deadline, 30, "failed");
        Instant afterDeadline = deadline.plusSeconds(1);
        assert policy.isLastAllowedAttempt(pastDeadline, afterDeadline);
        assert !policy.shouldRetry(pastDeadline, afterDeadline);
    }
}
