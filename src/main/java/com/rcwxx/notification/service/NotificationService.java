package com.rcwxx.notification.service;

import com.rcwxx.notification.api.JsonCodec;
import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.storage.NotificationStore;

import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class NotificationService {
    private static final Set<String> ALLOWED_METHODS = new HashSet<>(Arrays.asList("POST", "PUT", "PATCH"));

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
        validate(candidate);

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

    public List<NotificationRequest> list(DeliveryStatus status, String supplierId) {
        return store.list(status, supplierId);
    }

    private void validate(NotificationRequest notification) {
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
        if (notification.retryDelaySeconds() < 1) {
            throw new InvalidNotificationException("retryDelaySeconds must be at least 1");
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
}
