package com.rcwxx.notification.service;

import com.rcwxx.notification.api.JsonCodec;
import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.ManualResolution;
import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.storage.NotificationStore;

import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class NotificationService {
    private static final Set<String> ALLOWED_METHODS = new HashSet<>(Arrays.asList("POST", "PUT", "PATCH"));
    private static final Set<String> ALLOWED_OPERATOR_ROLES = new HashSet<>(Arrays.asList("operator", "developer"));
    private static final Duration DEFAULT_RETRY_WINDOW = Duration.ofHours(24);

    private final NotificationStore store;
    private final JsonCodec jsonCodec;
    private final Clock clock;

    public NotificationService(NotificationStore store, JsonCodec jsonCodec, Clock clock) {
        this.store = store;
        this.jsonCodec = jsonCodec;
        this.clock = clock;
    }

    public SubmissionResult submitJson(String json) throws IOException {
        Instant now = clock.instant();
        NotificationRequest candidate = jsonCodec.parseSubmitRequest(json, UUID.randomUUID().toString(), now);
        validate(candidate, now);

        Optional<NotificationRequest> duplicate = store.findDuplicate(candidate.supplierId(), candidate.businessReferenceId());
        if (duplicate.isPresent()) {
            return new SubmissionResult(duplicate.get(), true);
        }

        candidate.markPending(now);
        return new SubmissionResult(store.save(candidate), false);
    }

    public Optional<NotificationRequest> findById(String id) {
        return store.findById(id);
    }

    public List<NotificationRequest> list(
            DeliveryStatus status,
            String supplierId,
            String businessReferenceId,
            Instant createdFrom,
            Instant createdTo) {
        return store.list(status, supplierId, businessReferenceId, createdFrom, createdTo);
    }

    public NotificationRequest manualRetry(String id, String operatorRole, String operatorId, String reason) throws IOException {
        requireOperator(operatorRole, operatorId);
        NotificationRequest notification = store.findById(id)
                .orElseThrow(() -> new NotificationNotFoundException("notification not found"));
        if (notification.status() != DeliveryStatus.FINAL_FAILED) {
            throw new InvalidStateException("notification cannot be manually retried in current status");
        }
        Instant now = clock.instant();
        notification.markManualRetry(now);
        store.update(notification);
        store.appendManualResolution(new ManualResolution(
                UUID.randomUUID().toString(),
                notification.id(),
                operatorId,
                ManualResolution.ACTION_RETRY,
                reason,
                now));
        return notification;
    }

    public NotificationRequest markHandled(String id, String operatorRole, String operatorId, String reason) throws IOException {
        requireOperator(operatorRole, operatorId);
        NotificationRequest notification = store.findById(id)
                .orElseThrow(() -> new NotificationNotFoundException("notification not found"));
        if (notification.status() != DeliveryStatus.FINAL_FAILED) {
            throw new InvalidStateException("notification cannot be marked handled in current status");
        }
        Instant now = clock.instant();
        notification.markManuallyHandled(now);
        store.update(notification);
        store.appendManualResolution(new ManualResolution(
                UUID.randomUUID().toString(),
                notification.id(),
                operatorId,
                ManualResolution.ACTION_MARK_HANDLED,
                reason,
                now));
        return notification;
    }

    private void validate(NotificationRequest notification, Instant now) {
        requireText(notification.supplierId(), "supplierId is required");
        requireText(notification.businessReferenceId(), "businessReferenceId is required");
        requireText(notification.targetUrl(), "targetUrl is required");
        requireText(notification.method(), "method is required");
        requireText(notification.body(), "body is required");

        String method = notification.method().trim().toUpperCase();
        if (!ALLOWED_METHODS.contains(method)) {
            throw new InvalidNotificationException("method must be POST, PUT, or PATCH");
        }
        try {
            URI uri = URI.create(notification.targetUrl());
            String scheme = uri.getScheme();
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                throw new InvalidNotificationException("targetUrl must use http or https");
            }
        } catch (IllegalArgumentException exception) {
            throw new InvalidNotificationException("targetUrl is not a valid URI");
        }
        if (notification.maxAttempts() < 1) {
            throw new InvalidNotificationException("maxAttempts must be at least 1");
        }
        if (notification.maxAttempts() > JsonCodec.DEFAULT_MAX_ATTEMPTS) {
            throw new InvalidNotificationException("maxAttempts cannot exceed " + JsonCodec.DEFAULT_MAX_ATTEMPTS);
        }
        if (notification.retryDelaySeconds() < 1) {
            throw new InvalidNotificationException("retryDelaySeconds must be at least 1");
        }
        if (notification.retryDeadlineAt() != null) {
            Instant maxDeadline = notification.createdAt().plus(DEFAULT_RETRY_WINDOW);
            if (notification.retryDeadlineAt().isAfter(maxDeadline)) {
                throw new InvalidNotificationException("automatic retry cannot exceed 24 hours");
            }
        }
    }

    private void requireOperator(String operatorRole, String operatorId) {
        if (isBlank(operatorRole) || isBlank(operatorId)) {
            throw new ForbiddenOperatorException("operator role and id are required");
        }
        if (!ALLOWED_OPERATOR_ROLES.contains(operatorRole.trim().toLowerCase())) {
            throw new ForbiddenOperatorException("current caller cannot perform manual resolution");
        }
    }

    private void requireText(String value, String message) {
        if (isBlank(value)) {
            throw new InvalidNotificationException(message);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    public static class SubmissionResult {
        private final NotificationRequest notification;
        private final boolean duplicate;

        public SubmissionResult(NotificationRequest notification, boolean duplicate) {
            this.notification = notification;
            this.duplicate = duplicate;
        }

        public NotificationRequest notification() {
            return notification;
        }

        public boolean duplicate() {
            return duplicate;
        }
    }

    public static class InvalidNotificationException extends RuntimeException {
        public InvalidNotificationException(String message) {
            super(message);
        }
    }

    public static class NotificationNotFoundException extends RuntimeException {
        public NotificationNotFoundException(String message) {
            super(message);
        }
    }

    public static class InvalidStateException extends RuntimeException {
        public InvalidStateException(String message) {
            super(message);
        }
    }

    public static class ForbiddenOperatorException extends RuntimeException {
        public ForbiddenOperatorException(String message) {
            super(message);
        }
    }
}
