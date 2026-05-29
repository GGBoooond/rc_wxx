package com.rcwxx.notification;

import com.rcwxx.notification.api.JsonCodec;
import com.rcwxx.notification.api.NotificationHttpServer;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.storage.FileNotificationStore;
import com.sun.net.httpserver.HttpServer;

import java.net.InetSocketAddress;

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
            TestSupport.HttpResult created = TestSupport.request("POST", baseUrl + "/notifications", TestSupport.submitJson("http://localhost:65530/notify"));
            assert created.status == 202 : created.body;
            String id = created.body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

            TestSupport.HttpResult found = TestSupport.request("GET", baseUrl + "/notifications/" + id, null);
            assert found.status == 200 : found.body;
            assert found.body.contains("\"attemptCount\":0");

            TestSupport.HttpResult list = TestSupport.request("GET", baseUrl + "/notifications?status=PENDING&supplierId=crm", null);
            assert list.status == 200 : list.body;
            assert list.body.contains(id);
        } finally {
            server.stop(0);
        }
    }
}
