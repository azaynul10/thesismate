package com.thesismate.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.NotificationPreferenceResponse;
import com.thesismate.model.Notification;
import com.thesismate.model.NotificationPreference;
import com.thesismate.model.NotificationType;
import com.thesismate.repository.NotificationPreferenceRepository;
import com.thesismate.repository.NotificationRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationServiceTest {

    @Mock NotificationRepository notifications;
    @Mock NotificationPreferenceRepository preferences;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(notifications, preferences);
        when(notifications.save(any(Notification.class))).thenAnswer(i -> i.getArgument(0));
    }

    private Notification stored(long id, long recipientId) {
        Notification n = new Notification(recipientId, NotificationType.TASK, "Title", "Message", "/x");
        ReflectionTestUtils.setField(n, "id", id);
        when(notifications.findByIdAndRecipientId(id, recipientId)).thenReturn(Optional.of(n));
        return n;
    }

    @Test
    void createSavesWhenNoPreferenceExists() {
        service.create(1L, NotificationType.TASK, "Title", "Message", "/tasks");
        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).save(saved.capture());
        assertEquals(1L, saved.getValue().getRecipientId());
        assertEquals(NotificationType.TASK, saved.getValue().getType());
        assertEquals("/tasks", saved.getValue().getLink());
    }

    @Test
    void createIsSkippedWhenTheTypeIsTurnedOff() {
        when(preferences.findByUserIdAndType(1L, NotificationType.MEETING))
                .thenReturn(Optional.of(new NotificationPreference(1L, NotificationType.MEETING, false)));
        service.create(1L, NotificationType.MEETING, "Title", "Message", null);
        verify(notifications, never()).save(any(Notification.class));
    }

    @Test
    void aDisabledTypeDoesNotBlockOtherTypes() {
        when(preferences.findByUserIdAndType(1L, NotificationType.MEETING))
                .thenReturn(Optional.of(new NotificationPreference(1L, NotificationType.MEETING, false)));
        service.create(1L, NotificationType.DEADLINE, "Title", "Message", null);
        verify(notifications).save(any(Notification.class));
    }

    @Test
    void createIgnoresAMissingRecipient() {
        service.create(null, NotificationType.TASK, "Title", "Message", null);
        verify(notifications, never()).save(any(Notification.class));
    }

    @Test
    void longTextIsShortenedToFitTheColumns() {
        service.create(1L, NotificationType.TASK, "t".repeat(300), "m".repeat(2000), "/" + "l".repeat(400));
        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).save(saved.capture());
        assertEquals(200, saved.getValue().getTitle().length());
        assertEquals(1000, saved.getValue().getMessage().length());
        assertEquals(255, saved.getValue().getLink().length());
    }

    @Test
    void markReadSetsTheReadTime() {
        Notification n = stored(5L, 1L);
        service.markRead(1L, 5L);
        assertNotNull(n.getReadAt());
    }

    @Test
    void markReadOfAnotherUsersNotificationIsNotFound() {
        stored(5L, 1L);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.markRead(2L, 5L));
        assertEquals(404, ex.getStatusCode().value());
    }

    @Test
    void markReadKeepsTheOriginalTime() {
        Notification n = stored(5L, 1L);
        n.markRead();
        LocalDateTime first = n.getReadAt();
        service.markRead(1L, 5L);
        assertEquals(first, n.getReadAt());
    }

    @Test
    void markAllReadReturnsTheNumberUpdated() {
        when(notifications.markAllRead(eq(1L), any(LocalDateTime.class))).thenReturn(3);
        assertEquals(3, service.markAllRead(1L));
    }

    @Test
    void unreadCountComesFromTheRepository() {
        when(notifications.countByRecipientIdAndReadAtIsNull(1L)).thenReturn(4L);
        assertEquals(4L, service.unreadCount(1L));
    }

    @Test
    void listClampsATooLargeLimit() {
        service.list(1L, false, 500);
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(notifications).findByRecipientIdOrderByCreatedAtDescIdDesc(eq(1L), page.capture());
        assertEquals(100, page.getValue().getPageSize());
    }

    @Test
    void listClampsATooSmallLimit() {
        service.list(1L, false, 0);
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(notifications).findByRecipientIdOrderByCreatedAtDescIdDesc(eq(1L), page.capture());
        assertEquals(1, page.getValue().getPageSize());
    }

    @Test
    void unreadOnlyUsesTheUnreadQuery() {
        service.list(1L, true, 30);
        verify(notifications).findByRecipientIdAndReadAtIsNullOrderByCreatedAtDescIdDesc(eq(1L), any(Pageable.class));
        verify(notifications, never()).findByRecipientIdOrderByCreatedAtDescIdDesc(any(), any(Pageable.class));
    }

    @Test
    void preferencesDefaultToOn() {
        List<NotificationPreferenceResponse> result = service.getPreferences(1L);
        assertEquals(NotificationType.values().length, result.size());
        assertTrue(result.stream().allMatch(NotificationPreferenceResponse::enabled));
    }

    @Test
    void preferencesShowDisabledTypes() {
        when(preferences.findByUserId(1L)).thenReturn(
                List.of(new NotificationPreference(1L, NotificationType.MEETING, false)));
        List<NotificationPreferenceResponse> result = service.getPreferences(1L);
        assertFalse(result.stream().filter(p -> p.type().equals("MEETING")).findFirst().orElseThrow().enabled());
        assertTrue(result.stream().filter(p -> p.type().equals("TASK")).findFirst().orElseThrow().enabled());
    }

    @Test
    void updatePreferenceCreatesARow() {
        service.updatePreference(1L, NotificationType.DEADLINE, false);
        ArgumentCaptor<NotificationPreference> saved = ArgumentCaptor.forClass(NotificationPreference.class);
        verify(preferences).save(saved.capture());
        assertEquals(NotificationType.DEADLINE, saved.getValue().getType());
        assertFalse(saved.getValue().isEnabled());
    }

    @Test
    void updatePreferenceChangesAnExistingRow() {
        NotificationPreference existing = new NotificationPreference(1L, NotificationType.DEADLINE, true);
        when(preferences.findByUserIdAndType(1L, NotificationType.DEADLINE)).thenReturn(Optional.of(existing));
        service.updatePreference(1L, NotificationType.DEADLINE, false);
        assertFalse(existing.isEnabled());
        verify(preferences, never()).save(any(NotificationPreference.class));
    }
}