package com.rcwxx.notification;

import com.rcwxx.notification.api.NotificationHttpServer;
import com.rcwxx.notification.delivery.HttpNotificationClient;
import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.service.DeliveryWorker;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.service.RetryPolicy;
import com.rcwxx.notification.storage.FileNotificationStore;
import com.sun.net.httpserver.HttpServer;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

public class ManualResolutionTest {
    public static void main(String[] args) throws Exception {
        FileNotificationStore store = new FileNotificationStore(TestSupport.tempDir("manual"));
        NotificationService service = TestSupport.service(store);
        NotificationHttpServer server = new NotificationHttpServer(
                HttpServer.create(new InetSocketAddress(0), 0),
                service,
                new com.rcwxx.notification.api.JsonCodec());
        server.start();
        try {
            String baseUrl = "http://localhost:" + server.port();
            NotificationRequest failed = createFinalFailedNotification(store, service);

            TestSupport.HttpResult forbidden = TestSupport.requestWithHeaders(
                    "POST",
                    baseUrl + "/notifications/" + failed.id() + "/manual-retry",
                    "{\"reason\":\"try again\"}",
                    "X-Operator-Role", "business",
                    "X-Operator-Id", "app-a");
            assert forbidden.status == 403 : forbidden.body;

            TestSupport.HttpResult retry = TestSupport.requestWithHeaders(
                    "POST",
                    baseUrl + "/notifications/" + failed.id() + "/manual-retry",
                    "{\"reason\":\"供应商配置已修复\"}",
                    "X-Operator-Role", "operator",
                    "X-Operator-Id", "ops-001");
            assert retry.status == 200 : retry.body;
            assert retry.body.contains("\"status\":\"PENDING\"");

            NotificationRequest pending = store.findById(failed.id()).orElseThrow(AssertionError::new);
            assert pending.status() == DeliveryStatus.PENDING;
            assert store.manualResolutionsFor(failed.id()).size() == 1;

            DeliveryWorker worker = new DeliveryWorker(
                    store,
                    new AlwaysFailClient(),
                    new RetryPolicy(),
                    Clock.fixed(Instant.parse("2026-05-29T08:00:00Z"), ZoneOffset.UTC),
                    Duration.ofMillis(10));
            worker.processOnce();
            NotificationRequest failedAgain = store.findById(failed.id()).orElseThrow(AssertionError::new);
            assert failedAgain.status() == DeliveryStatus.FINAL_FAILED;

            TestSupport.HttpResult handled = TestSupport.requestWithHeaders(
                    "POST",
                    baseUrl + "/notifications/" + failed.id() + "/mark-handled",
                    "{\"reason\":\"已通过供应商后台手动补单\"}",
                    "X-Operator-Role", "developer",
                    "X-Operator-Id", "dev-001");
            assert handled.status == 200 : handled.body;
            assert handled.body.contains("\"status\":\"MANUALLY_HANDLED\"");

            NotificationRequest manualHandled = store.findById(failed.id()).orElseThrow(AssertionError::new);
            assert manualHandled.status() == DeliveryStatus.MANUALLY_HANDLED;
            assert store.manualResolutionsFor(failed.id()).size() == 2;

            worker.processOnce();
            NotificationRequest stillHandled = store.findById(failed.id()).orElseThrow(AssertionError::new);
            assert stillHandled.status() == DeliveryStatus.MANUALLY_HANDLED;
        } finally {
            server.stop(0);
        }
    }

    private static NotificationRequest createFinalFailedNotification(
            FileNotificationStore store,
            NotificationService service) throws Exception {
        String json = TestSupport.submitJson("http://example.test/notify")
                .replace("\"maxAttempts\":3", "\"maxAttempts\":1");
        NotificationRequest notification = service.submitJson(json).notification();
        DeliveryWorker worker = new DeliveryWorker(
                store,
                new AlwaysFailClient(),
                new RetryPolicy(),
                Clock.fixed(Instant.parse("2026-05-29T08:00:00Z"), ZoneOffset.UTC),
                Duration.ofMillis(10));
        worker.processOnce();
        NotificationRequest failed = store.findById(notification.id()).orElseThrow(AssertionError::new);
        assert failed.status() == DeliveryStatus.FINAL_FAILED;
        return failed;
    }

    private static class AlwaysFailClient extends HttpNotificationClient {
        @Override
        public DeliveryResult send(NotificationRequest notification) {
            return DeliveryResult.failure(503, "HTTP status 503");
        }
    }
}
