package com.rcwxx.notification.service;

import com.rcwxx.notification.domain.NotificationRequest;

import java.time.Duration;
import java.time.Instant;

public class RetryPolicy {
    public boolean isLastAllowedAttempt(NotificationRequest notification) {
        return notification.attemptCount() + 1 >= notification.maxAttempts();
    }

    public Instant nextAttemptAt(NotificationRequest notification, Instant now) {
        int seconds = Math.max(1, notification.retryDelaySeconds());
        return now.plus(Duration.ofSeconds(seconds));
    }
}
