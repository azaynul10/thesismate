package com.thesismate.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.thesismate.event.NotificationRequestedEvent;

/**
 * F10: saves requested notifications once the publisher's transaction has committed, so a rolled
 * back approval never leaves a notification behind. A failure here is logged and never reaches
 * the caller.
 */
@Component
public class NotificationListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);

    private final NotificationService service;

    public NotificationListener(NotificationService service) {
        this.service = service;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(NotificationRequestedEvent event) {
        try {
            service.create(event.recipientId(), event.type(), event.title(), event.message(), event.link());
        } catch (RuntimeException e) {
            log.warn("Could not save {} notification for user {}", event.type(), event.recipientId(), e);
        }
    }
}