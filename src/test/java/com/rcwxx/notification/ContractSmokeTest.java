package com.rcwxx.notification;

import com.rcwxx.notification.api.JsonCodec;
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

public class ContractSmokeTest {
    public static void main(String[] args) throws Exception {
        FileNotificationStore store = new FileNotificationStore(TestSupport.tempDir("contract"));
        NotificationService service = TestSupport.service(store);
        NotificationHttpServer server = new NotificationHttpServer(
                HttpServer.create(new InetSocketAddress(0), 0),
                service,
                new JsonCodec());
        server.start();
        try {
            String baseUrl = "http://localhost:" + server.port();
            TestSupport.HttpResult created = TestSupport.request("POST", baseUrl + "/notifications", TestSupport.submitJsonWithDefaults("http://localhost:65530/notify"));
            assert created.status == 202 : created.body;
            String id = created.body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

            TestSupport.HttpResult found = TestSupport.request("GET", baseUrl + "/notifications/" + id, null);
            assert found.status == 200 : found.body;
            assert found.body.contains("\"attemptCount\":0");
            assert found.body.contains("\"maxAttempts\":10");
            assert found.body.contains("\"retryDeadlineAt\"");

            TestSupport.HttpResult list = TestSupport.request("GET", baseUrl + "/notifications?status=PENDING&supplierId=crm", null);
            assert list.status == 200 : list.body;
            assert list.body.contains(id);

            TestSupport.HttpResult duplicate = TestSupport.request("POST", baseUrl + "/notifications", TestSupport.submitJsonWithDefaults("http://localhost:65530/notify"));
            assert duplicate.status == 409 : duplicate.body;
            assert duplicate.body.contains("\"duplicate\":true");
            assert duplicate.body.contains("\"status\":");

            testManualEndpoints(baseUrl, store, service);
        } finally {
            server.stop(0);
        }
    }

    private static void testManualEndpoints(String baseUrl, FileNotificationStore store, NotificationService service) throws Exception {
        String json = TestSupport.submitJson("http://example.test/notify")
                .replace("\"businessReferenceId\":\"subscription-1\"", "\"businessReferenceId\":\"manual-contract-1\"")
                .replace("\"maxAttempts\":3", "\"maxAttempts\":1");
        NotificationRequest notification = service.submitJson(json).notification();
        DeliveryWorker worker = new DeliveryWorker(
                store,
                new AlwaysFailClient(),
                new RetryPolicy(),
                Clock.fixed(Instant.parse("2026-05-29T08:00:00Z"), ZoneOffset.UTC),
                Duration.ofMillis(10));
        worker.processOnce();

        TestSupport.HttpResult forbidden = TestSupport.requestWithHeaders(
                "POST",
                baseUrl + "/notifications/" + notification.id() + "/manual-retry",
                "{\"reason\":\"try again\"}",
                "X-Operator-Role", "business",
                "X-Operator-Id", "app-a");
        assert forbidden.status == 403 : forbidden.body;

        TestSupport.HttpResult retry = TestSupport.requestWithHeaders(
                "POST",
                baseUrl + "/notifications/" + notification.id() + "/manual-retry",
                "{\"reason\":\"供应商配置已修复\"}",
                "X-Operator-Role", "operator",
                "X-Operator-Id", "ops-001");
        assert retry.status == 200 : retry.body;
        assert retry.body.contains("\"status\":\"PENDING\"");

        worker.processOnce();
        NotificationRequest failedAgain = store.findById(notification.id()).orElseThrow(AssertionError::new);
        assert failedAgain.status() == DeliveryStatus.FINAL_FAILED;

        TestSupport.HttpResult handled = TestSupport.requestWithHeaders(
                "POST",
                baseUrl + "/notifications/" + notification.id() + "/mark-handled",
                "{\"reason\":\"已通过供应商后台手动补单\"}",
                "X-Operator-Role", "developer",
                "X-Operator-Id", "dev-001");
        assert handled.status == 200 : handled.body;
        assert handled.body.contains("\"status\":\"MANUALLY_HANDLED\"");
    }

    private static class AlwaysFailClient extends HttpNotificationClient {
        @Override
        public DeliveryResult send(NotificationRequest notification) {
            return DeliveryResult.failure(503, "HTTP status 503");
        }
    }
}
