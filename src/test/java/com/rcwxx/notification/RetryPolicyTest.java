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

public class RetryPolicyTest {
    public static void main(String[] args) throws Exception {
        FileNotificationStore store = new FileNotificationStore(TestSupport.tempDir("retry"));
        NotificationService service = TestSupport.service(store);
        NotificationRequest notification = service.submitJson(
                TestSupport.submitJson("http://example.test/notify").replace("\"maxAttempts\":3", "\"maxAttempts\":1"))
                .notification();
        DeliveryWorker worker = new DeliveryWorker(
                store,
                new AlwaysFailClient(),
                new RetryPolicy(),
                Clock.fixed(Instant.parse("2026-05-29T08:00:00Z"), ZoneOffset.UTC),
                Duration.ofMillis(10));

        worker.processOnce();
        NotificationRequest failed = store.findById(notification.id()).orElseThrow(AssertionError::new);
        assert failed.status() == DeliveryStatus.FINAL_FAILED;
        assert failed.attemptCount() == 1;
        assert failed.latestFailureReason().contains("HTTP status 503");
    }

    private static class AlwaysFailClient extends HttpNotificationClient {
        @Override
        public DeliveryResult send(NotificationRequest notification) {
            return DeliveryResult.failure(503, "HTTP status 503");
        }
    }
}
