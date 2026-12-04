package com.thesismate.event;

import com.thesismate.model.NotificationType;

/**
 * F10: publish this from any service to notify one user. It is saved after the publishing
 * transaction commits, and skipped when the user turned that type off.
 */
public record NotificationRequestedEvent(
        Long recipientId,
        NotificationType type,
        String title,
        String message,
        String link) {
}