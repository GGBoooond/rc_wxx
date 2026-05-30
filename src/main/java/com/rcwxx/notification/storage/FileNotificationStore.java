package com.rcwxx.notification.storage;

import com.rcwxx.notification.api.JsonCodec;
import com.rcwxx.notification.domain.DeliveryAttempt;
import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.ManualResolution;
import com.rcwxx.notification.domain.NotificationRequest;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

public class FileNotificationStore implements NotificationStore {
    private final Path notificationsFile;
    private final Path attemptsFile;
    private final Path manualResolutionsFile;
    private final JsonCodec jsonCodec;
    private final Map<String, NotificationRequest> notifications = new LinkedHashMap<>();
    private final List<DeliveryAttempt> attempts = new ArrayList<>();
    private final List<ManualResolution> manualResolutions = new ArrayList<>();

    public FileNotificationStore(Path dataDir) throws IOException {
        this(dataDir, new JsonCodec());
    }

    public FileNotificationStore(Path dataDir, JsonCodec jsonCodec) throws IOException {
        Files.createDirectories(dataDir);
        this.notificationsFile = dataDir.resolve("notifications.jsonl");
        this.attemptsFile = dataDir.resolve("attempts.jsonl");
        this.manualResolutionsFile = dataDir.resolve("manual-resolutions.jsonl");
        this.jsonCodec = jsonCodec;
        load();
    }

    @Override
    public synchronized NotificationRequest save(NotificationRequest notification) throws IOException {
        notifications.put(notification.id(), notification);
        append(notificationsFile, jsonCodec.notificationLine(notification));
        return notification;
    }

    @Override
    public synchronized NotificationRequest update(NotificationRequest notification) throws IOException {
        notifications.put(notification.id(), notification);
        append(notificationsFile, jsonCodec.notificationLine(notification));
        return notification;
    }

    @Override
    public synchronized Optional<NotificationRequest> findById(String id) {
        return Optional.ofNullable(notifications.get(id));
    }

    @Override
    public synchronized Optional<NotificationRequest> findDuplicate(String supplierId, String businessReferenceId) {
        return notifications.values().stream()
                .filter(notification -> supplierId.equals(notification.supplierId()))
                .filter(notification -> businessReferenceId.equals(notification.businessReferenceId()))
                .findFirst();
    }

    @Override
    public synchronized List<NotificationRequest> list(
            DeliveryStatus status,
            String supplierId,
            String businessReferenceId,
            Instant createdFrom,
            Instant createdTo) {
        return notifications.values().stream()
                .filter(notification -> status == null || notification.status() == status)
                .filter(notification -> isBlank(supplierId) || supplierId.equals(notification.supplierId()))
                .filter(notification -> isBlank(businessReferenceId)
                        || businessReferenceId.equals(notification.businessReferenceId()))
                .filter(notification -> createdFrom == null || !notification.createdAt().isBefore(createdFrom))
                .filter(notification -> createdTo == null || !notification.createdAt().isAfter(createdTo))
                .collect(Collectors.toList());
    }

    @Override
    public synchronized List<NotificationRequest> findDue(Instant now) {
        return notifications.values().stream()
                .filter(notification -> notification.status() == DeliveryStatus.PENDING)
                .filter(notification -> notification.nextAttemptAt() == null || !notification.nextAttemptAt().isAfter(now))
                .collect(Collectors.toList());
    }

    @Override
    public synchronized void appendAttempt(DeliveryAttempt attempt) throws IOException {
        attempts.add(attempt);
        append(attemptsFile, jsonCodec.attemptLine(attempt));
    }

    @Override
    public synchronized List<DeliveryAttempt> attemptsFor(String notificationId) {
        return attempts.stream()
                .filter(attempt -> attempt.notificationId().equals(notificationId))
                .collect(Collectors.toList());
    }

    @Override
    public synchronized void appendManualResolution(ManualResolution resolution) throws IOException {
        manualResolutions.add(resolution);
        append(manualResolutionsFile, jsonCodec.manualResolutionLine(resolution));
    }

    @Override
    public synchronized List<ManualResolution> manualResolutionsFor(String notificationId) {
        return manualResolutions.stream()
                .filter(resolution -> resolution.notificationId().equals(notificationId))
                .collect(Collectors.toList());
    }

    private void load() throws IOException {
        if (Files.exists(notificationsFile)) {
            for (String line : Files.readAllLines(notificationsFile, StandardCharsets.UTF_8)) {
                if (!isBlank(line)) {
                    NotificationRequest notification = jsonCodec.parseNotificationLine(line);
                    notifications.put(notification.id(), notification);
                }
            }
        }
        if (Files.exists(attemptsFile)) {
            for (String line : Files.readAllLines(attemptsFile, StandardCharsets.UTF_8)) {
                if (!isBlank(line)) {
                    attempts.add(jsonCodec.parseAttemptLine(line));
                }
            }
        }
        if (Files.exists(manualResolutionsFile)) {
            for (String line : Files.readAllLines(manualResolutionsFile, StandardCharsets.UTF_8)) {
                if (!isBlank(line)) {
                    manualResolutions.add(jsonCodec.parseManualResolutionLine(line));
                }
            }
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private void append(Path file, String line) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(
                file,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND)) {
            writer.write(line);
            writer.newLine();
        }
    }
}
