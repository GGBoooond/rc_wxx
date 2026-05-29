package com.rcwxx.notification;

import com.rcwxx.notification.api.JsonCodec;
import com.rcwxx.notification.api.NotificationHttpServer;
import com.rcwxx.notification.delivery.HttpNotificationClient;
import com.rcwxx.notification.service.DeliveryWorker;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.service.RetryPolicy;
import com.rcwxx.notification.storage.FileNotificationStore;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;
import java.time.Duration;

public class App {
    public static void main(String[] args) throws Exception {
        int port = intArg(args, "--port", 8080);
        Path dataDir = Paths.get(stringArg(args, "--data-dir", "data/notifications"));

        JsonCodec jsonCodec = new JsonCodec();
        FileNotificationStore store = new FileNotificationStore(dataDir, jsonCodec);
        NotificationService service = new NotificationService(store, jsonCodec, Clock.systemUTC());
        DeliveryWorker worker = new DeliveryWorker(
                store,
                new HttpNotificationClient(),
                new RetryPolicy(),
                Clock.systemUTC(),
                Duration.ofSeconds(1));
        NotificationHttpServer server = new NotificationHttpServer(port, service, jsonCodec);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            worker.close();
            server.stop(1);
        }));

        worker.start();
        server.start();
        System.out.println("Notification service listening on port " + server.port());
    }

    private static int intArg(String[] args, String name, int defaultValue) {
        return Integer.parseInt(stringArg(args, name, String.valueOf(defaultValue)));
    }

    private static String stringArg(String[] args, String name, String defaultValue) {
        for (int i = 0; i < args.length - 1; i++) {
            if (name.equals(args[i])) {
                return args[i + 1];
            }
        }
        return defaultValue;
    }
}
