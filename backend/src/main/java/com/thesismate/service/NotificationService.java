package com.thesismate.service;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.NotificationPreferenceResponse;
import com.thesismate.dto.NotificationResponse;
import com.thesismate.model.Notification;
import com.thesismate.model.NotificationPreference;
import com.thesismate.model.NotificationType;
import com.thesismate.repository.NotificationPreferenceRepository;
import com.thesismate.repository.NotificationRepository;

/** F10: stores in-app notifications, counts unread ones and applies per-event preferences. */
@Service
public class NotificationService {

    private static final int MAX_LIMIT = 100;

    private final NotificationRepository notifications;
    private final NotificationPreferenceRepository preferences;

    public NotificationService(NotificationRepository notifications,
                               NotificationPreferenceRepository preferences) {
        this.notifications = notifications;
        this.preferences = preferences;
    }

    /**
     * Runs in its own transaction because it is called after the publisher's transaction has
     * committed. A user who switched this type off gets nothing.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void create(Long recipientId, NotificationType type, String title, String message, String link) {
        if (recipientId == null || type == null) {
            return;
        }
        boolean enabled = preferences.findByUserIdAndType(recipientId, type)
                .map(NotificationPreference::isEnabled)
                .orElse(true);
        if (!enabled) {
            return;
        }
        notifications.save(new Notification(recipientId, type,
                cut(title, 200), cut(message, 1000), link == null ? null : cut(link, 255)));
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> list(Long userId, boolean unreadOnly, int limit) {
        PageRequest page = PageRequest.of(0, Math.max(1, Math.min(limit, MAX_LIMIT)));
        List<Notification> found = unreadOnly
                ? notifications.findByRecipientIdAndReadAtIsNullOrderByCreatedAtDescIdDesc(userId, page)
                : notifications.findByRecipientIdOrderByCreatedAtDescIdDesc(userId, page);
        return found.stream().map(NotificationService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notifications.countByRecipientIdAndReadAtIsNull(userId);
    }

    @Transactional
    public NotificationResponse markRead(Long userId, Long notificationId) {
        // Someone else's notification looks the same as a missing one.
        Notification n = notifications.findByIdAndRecipientId(notificationId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        n.markRead();
        return toResponse(n);
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notifications.markAllRead(userId, LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public List<NotificationPreferenceResponse> getPreferences(Long userId) {
        Map<NotificationType, Boolean> saved = new EnumMap<>(NotificationType.class);
        for (NotificationPreference p : preferences.findByUserId(userId)) {
            saved.put(p.getType(), p.isEnabled());
        }
        return java.util.Arrays.stream(NotificationType.values())
                .map(t -> new NotificationPreferenceResponse(t.name(), t.label(), saved.getOrDefault(t, true)))
                .toList();
    }

    @Transactional
    public NotificationPreferenceResponse updatePreference(Long userId, NotificationType type, boolean enabled) {
        NotificationPreference existing = preferences.findByUserIdAndType(userId, type).orElse(null);
        if (existing != null) {
            existing.setEnabled(enabled);
        } else {
            preferences.save(new NotificationPreference(userId, type, enabled));
        }
        return new NotificationPreferenceResponse(type.name(), type.label(), enabled);
    }

    private static String cut(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max - 3) + "...";
    }

    private static NotificationResponse toResponse(Notification n) {
        return new NotificationResponse(n.getId(), n.getType().name(), n.getType().label(), n.getTitle(),
                n.getMessage(), n.getLink(), n.getReadAt() != null, n.getCreatedAt(), n.getReadAt());
    }
}