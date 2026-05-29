package com.rcwxx.notification.domain;

public class SupplierTarget {
    private final String supplierId;
    private final String displayName;
    private final int defaultMaxAttempts;
    private final int defaultRetryDelaySeconds;

    public SupplierTarget(String supplierId, String displayName, int defaultMaxAttempts, int defaultRetryDelaySeconds) {
        if (defaultMaxAttempts < 1 || defaultRetryDelaySeconds < 1) {
            throw new IllegalArgumentException("default attempts and retry delay must be positive");
        }
        this.supplierId = supplierId;
        this.displayName = displayName;
        this.defaultMaxAttempts = defaultMaxAttempts;
        this.defaultRetryDelaySeconds = defaultRetryDelaySeconds;
    }

    public String supplierId() {
        return supplierId;
    }

    public String displayName() {
        return displayName;
    }

    public int defaultMaxAttempts() {
        return defaultMaxAttempts;
    }

    public int defaultRetryDelaySeconds() {
        return defaultRetryDelaySeconds;
    }
}
