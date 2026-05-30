package com.rcwxx.notification.service;

import com.rcwxx.notification.delivery.HttpNotificationClient;
import com.rcwxx.notification.delivery.HttpNotificationClient.DeliveryResult;
import com.rcwxx.notification.domain.DeliveryAttempt;
import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.storage.NotificationStore;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

public class DeliveryWorker implements AutoCloseable {
    private final NotificationStore store;
    private final HttpNotificationClient client;
    private final RetryPolicy retryPolicy;
    private final Clock clock;
    private final Duration pollInterval;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private Thread thread;

    public DeliveryWorker(NotificationStore store, HttpNotificationClient client, RetryPolicy retryPolicy, Clock clock, Duration pollInterval) {
        this.store = store;
        this.client = client;
        this.retryPolicy = retryPolicy;
        this.clock = clock;
        this.pollInterval = pollInterval;
    }

    public int processOnce() throws IOException {
        Instant now = clock.instant();
        int processed = 0;
        for (NotificationRequest notification : store.findDue(now)) {
            if (notification.status() == DeliveryStatus.MANUALLY_HANDLED
                    || notification.status() == DeliveryStatus.FINAL_FAILED
                    || notification.status() == DeliveryStatus.DELIVERED) {
                continue;
            }
            if (retryPolicy.isPastRetryDeadline(notification, now)) {
                notification.markFinalFailure(now, "retry deadline exceeded");
                store.update(notification);
                processed++;
                continue;
            }
            process(notification, now);
            processed++;
        }
        return processed;
    }

    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        thread = new Thread(this::loop, "notification-delivery-worker");
        thread.setDaemon(true);
        thread.start();
    }

    private void loop() {
        while (running.get()) {
            try {
                processOnce();
                Thread.sleep(pollInterval.toMillis());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                running.set(false);
            } catch (Exception exception) {
                System.err.println("Delivery worker error: " + exception.getMessage());
            }
        }
    }

    private void process(NotificationRequest notification, Instant startedAt) throws IOException {
        int attemptNumber = notification.attemptCount() + 1;
        notification.markDelivering(startedAt);
        store.update(notification);

        DeliveryResult result = client.send(notification);
        Instant finishedAt = clock.instant();
        if (result.success()) {
            notification.markDelivered(finishedAt);
            store.update(notification);
            store.appendAttempt(new DeliveryAttempt(
                    UUID.randomUUID().toString(),
                    notification.id(),
                    attemptNumber,
                    startedAt,
                    finishedAt,
                    "SUCCESS",
                    result.responseStatus(),
                    null));
            return;
        }

        String reason = result.failureReason() == null ? "delivery failed" : result.failureReason();
        if (retryPolicy.isLastAllowedAttempt(notification, finishedAt)) {
            notification.markFinalFailure(finishedAt, reason);
        } else {
            notification.markRetryableFailure(finishedAt, reason, retryPolicy.nextAttemptAt(notification, finishedAt));
        }
        store.update(notification);
        store.appendAttempt(new DeliveryAttempt(
                UUID.randomUUID().toString(),
                notification.id(),
                attemptNumber,
                startedAt,
                finishedAt,
                "FAILURE",
                result.responseStatus(),
                reason));
    }

    @Override
    public void close() {
        running.set(false);
        if (thread != null) {
            thread.interrupt();
        }
    }
}
