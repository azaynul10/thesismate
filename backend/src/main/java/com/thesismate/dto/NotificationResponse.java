package com.thesismate.dto;

import java.time.LocalDateTime;

public record NotificationResponse(
        Long id,
        String type,
        String typeLabel,
        String title,
        String message,
        String link,
        boolean read,
        LocalDateTime createdAt,
        LocalDateTime readAt) {
}