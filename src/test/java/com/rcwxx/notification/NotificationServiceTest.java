package com.rcwxx.notification;

import com.rcwxx.notification.delivery.HttpNotificationClient;
import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.service.DeliveryWorker;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.service.RetryPolicy;
import com.rcwxx.notification.storage.FileNotificationStore;

public class NotificationServiceTest {
    public static void main(String[] args) throws Exception {
        FileNotificationStore store = new FileNotificationStore(TestSupport.tempDir("service"));
        NotificationService service = TestSupport.service(store);

        NotificationService.SubmissionResult first = service.submitJson(TestSupport.submitJson("http://localhost:65530/notify"));
        NotificationService.SubmissionResult second = service.submitJson(TestSupport.submitJson("http://localhost:65530/notify"));

        NotificationRequest notification = first.notification();
        assert !first.duplicate();
        assert second.duplicate();
        assert second.notification().id().equals(notification.id());
        assert store.list(null, null, null, null, null).size() == 1;

        testDuplicateAfterFinalFailed();
    }

    private static void testDuplicateAfterFinalFailed() throws Exception {
        FileNotificationStore store = new FileNotificationStore(TestSupport.tempDir("service-final"));
        NotificationService service = TestSupport.service(store);
        String json = TestSupport.submitJson("http://example.test/notify")
                .replace("\"maxAttempts\":3", "\"maxAttempts\":1");
        NotificationRequest notification = service.submitJson(json).notification();
        DeliveryWorker worker = new DeliveryWorker(
                store,
                new AlwaysFailClient(),
                new RetryPolicy(),
                java.time.Clock.fixed(java.time.Instant.parse("2026-05-29T08:00:00Z"), java.time.ZoneOffset.UTC),
                java.time.Duration.ofMillis(10));
        worker.processOnce();
        NotificationRequest failed = store.findById(notification.id()).orElseThrow(AssertionError::new);
        assert failed.status() == DeliveryStatus.FINAL_FAILED;

        NotificationService.SubmissionResult resubmit = service.submitJson(json);
        assert resubmit.duplicate();
        assert resubmit.notification().id().equals(notification.id());
        assert resubmit.notification().status() == DeliveryStatus.FINAL_FAILED;
    }

    private static class AlwaysFailClient extends HttpNotificationClient {
        @Override
        public DeliveryResult send(NotificationRequest notification) {
            return DeliveryResult.failure(503, "HTTP status 503");
        }
    }
}
