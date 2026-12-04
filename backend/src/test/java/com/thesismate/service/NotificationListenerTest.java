package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.NotificationType;

class NotificationListenerTest {

    private final NotificationService service = mock(NotificationService.class);
    private final NotificationListener listener = new NotificationListener(service);
    private final NotificationRequestedEvent event = new NotificationRequestedEvent(
            7L, NotificationType.TASK, "Title", "Message", "/tasks");

    @Test
    void passesTheEventToTheService() {
        listener.on(event);
        verify(service).create(7L, NotificationType.TASK, "Title", "Message", "/tasks");
    }

    @Test
    void aFailureNeverReachesThePublisher() {
        doThrow(new RuntimeException("db down")).when(service)
                .create(7L, NotificationType.TASK, "Title", "Message", "/tasks");
        assertDoesNotThrow(() -> listener.on(event));
    }
}