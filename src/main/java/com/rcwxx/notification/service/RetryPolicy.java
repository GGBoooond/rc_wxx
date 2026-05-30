package com.rcwxx.notification.service;

import com.rcwxx.notification.domain.NotificationRequest;

import java.time.Duration;
import java.time.Instant;

public class RetryPolicy {
    public boolean isLastAllowedAttempt(NotificationRequest notification, Instant now) {
        if (notification.attemptCount() + 1 >= notification.maxAttempts()) {
            return true;
        }
        return notification.isPastRetryDeadline(now);
    }

    public boolean shouldRetry(NotificationRequest notification, Instant now) {
        return !isLastAllowedAttempt(notification, now);
    }

    public boolean isPastRetryDeadline(NotificationRequest notification, Instant now) {
        return notification.isPastRetryDeadline(now);
    }

    public Instant nextAttemptAt(NotificationRequest notification, Instant now) {
        int seconds = Math.max(1, notification.retryDelaySeconds());
        Instant candidate = now.plus(Duration.ofSeconds(seconds));
        if (notification.retryDeadlineAt() != null && candidate.isAfter(notification.retryDeadlineAt())) {
            return notification.retryDeadlineAt();
        }
        return candidate;
    }
}
