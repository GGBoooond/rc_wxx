package com.rcwxx.notification.storage;

import com.rcwxx.notification.domain.DeliveryAttempt;
import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.ManualResolution;
import com.rcwxx.notification.domain.NotificationRequest;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationStore {
    NotificationRequest save(NotificationRequest notification) throws IOException;

    NotificationRequest update(NotificationRequest notification) throws IOException;

    Optional<NotificationRequest> findById(String id);

    Optional<NotificationRequest> findDuplicate(String supplierId, String businessReferenceId);

    List<NotificationRequest> list(
            DeliveryStatus status,
            String supplierId,
            String businessReferenceId,
            Instant createdFrom,
            Instant createdTo);

    List<NotificationRequest> findDue(Instant now);

    void appendAttempt(DeliveryAttempt attempt) throws IOException;

    List<DeliveryAttempt> attemptsFor(String notificationId);

    void appendManualResolution(ManualResolution resolution) throws IOException;

    List<ManualResolution> manualResolutionsFor(String notificationId);
}
