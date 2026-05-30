package com.rcwxx.notification.domain;

import java.time.Instant;
import java.util.Objects;

public class ManualResolution {
    public static final String ACTION_RETRY = "RETRY";
    public static final String ACTION_MARK_HANDLED = "MARK_HANDLED";

    private final String id;
    private final String notificationId;
    private final String operator;
    private final String action;
    private final String reason;
    private final Instant createdAt;

    public ManualResolution(
            String id,
            String notificationId,
            String operator,
            String action,
            String reason,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.notificationId = Objects.requireNonNull(notificationId, "notificationId");
        this.operator = Objects.requireNonNull(operator, "operator");
        this.action = Objects.requireNonNull(action, "action");
        this.reason = Objects.requireNonNull(reason, "reason");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public String id() {
        return id;
    }

    public String notificationId() {
        return notificationId;
    }

    public String operator() {
        return operator;
    }

    public String action() {
        return action;
    }

    public String reason() {
        return reason;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
