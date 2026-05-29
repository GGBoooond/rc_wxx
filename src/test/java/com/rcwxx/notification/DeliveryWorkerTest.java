package com.rcwxx.notification;

import com.rcwxx.notification.delivery.HttpNotificationClient;
import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.service.DeliveryWorker;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.service.RetryPolicy;
import com.rcwxx.notification.storage.FileNotificationStore;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

public class DeliveryWorkerTest {
    public static void main(String[] args) throws Exception {
        FileNotificationStore store = new FileNotificationStore(TestSupport.tempDir("worker"));
        NotificationService service = TestSupport.service(store);
        NotificationRequest notification = service.submitJson(TestSupport.submitJson("http://example.test/notify")).notification();
        CountingClient client = new CountingClient();
        DeliveryWorker worker = new DeliveryWorker(
                store,
                client,
                new ImmediateRetryPolicy(),
                Clock.fixed(Instant.parse("2026-05-29T08:00:00Z"), ZoneOffset.UTC),
                Duration.ofMillis(10));

        worker.processOnce();
        NotificationRequest afterFirst = store.findById(notification.id()).orElseThrow(AssertionError::new);
        assert afterFirst.status() == DeliveryStatus.PENDING;
        assert afterFirst.attemptCount() == 1;
        assert afterFirst.latestFailureReason().contains("HTTP status 500");

        worker.processOnce();
        NotificationRequest afterSecond = store.findById(notification.id()).orElseThrow(AssertionError::new);
        assert afterSecond.status() == DeliveryStatus.DELIVERED;
        assert afterSecond.attemptCount() == 2;
        assert store.attemptsFor(notification.id()).size() == 2;
    }

    private static class CountingClient extends HttpNotificationClient {
        private int count;

        @Override
        public DeliveryResult send(NotificationRequest notification) {
            count++;
            if (count == 1) {
                return DeliveryResult.failure(500, "HTTP status 500");
            }
            return DeliveryResult.success(200);
        }
    }

    private static class ImmediateRetryPolicy extends RetryPolicy {
        @Override
        public Instant nextAttemptAt(NotificationRequest notification, Instant now) {
            return now;
        }
    }
}
