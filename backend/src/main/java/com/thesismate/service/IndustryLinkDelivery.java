package com.thesismate.service;

import java.time.LocalDateTime;

/**
 * F22: how a verification link reaches the industry supervisor. The project has no mail service yet, so
 * the two implementations below only log. A real implementation (SMTP, an email API) replaces them by
 * implementing this one method; nothing else changes. The intern never sees the link, which is what stops
 * an intern from verifying their own logbook.
 */
public interface IndustryLinkDelivery {

    void deliver(String toEmail, String toName, String studentName, String url, LocalDateTime expiresAt);
}
