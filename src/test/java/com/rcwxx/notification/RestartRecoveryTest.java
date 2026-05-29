package com.rcwxx.notification;

import com.rcwxx.notification.delivery.HttpNotificationClient;
import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.service.DeliveryWorker;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.service.RetryPolicy;
import com.rcwxx.notification.storage.FileNotificationStore;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

public class RestartRecoveryTest {
    public static void main(String[] args) throws Exception {
        Path dataDir = TestSupport.tempDir("restart");
        FileNotificationStore beforeRestart = new FileNotificationStore(dataDir);
        NotificationService service = TestSupport.service(beforeRestart);
        NotificationRequest notification = service.submitJson(TestSupport.submitJson("http://example.test/notify")).notification();

        FileNotificationStore afterRestart = new FileNotificationStore(dataDir);
        DeliveryWorker worker = new DeliveryWorker(
                afterRestart,
                new SuccessClient(),
                new RetryPolicy(),
                Clock.fixed(Instant.parse("2026-05-29T08:00:00Z"), ZoneOffset.UTC),
                Duration.ofMillis(10));
        worker.processOnce();

        NotificationRequest delivered = afterRestart.findById(notification.id()).orElseThrow(AssertionError::new);
        assert delivered.status() == DeliveryStatus.DELIVERED;
        assert delivered.attemptCount() == 1;
    }

    private static class SuccessClient extends HttpNotificationClient {
        @Override
        public DeliveryResult send(NotificationRequest notification) {
            return DeliveryResult.success(200);
        }
    }
}
