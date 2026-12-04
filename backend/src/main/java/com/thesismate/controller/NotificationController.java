package com.thesismate.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.NotificationPreferenceResponse;
import com.thesismate.dto.NotificationResponse;
import com.thesismate.model.NotificationType;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.NotificationService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** F10: the signed-in user's own notifications and preferences. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    public record UnreadCount(long count) {
    }

    public record ReadAll(int updated) {
    }

    public record UpdatePreferenceRequest(
            @NotNull(message = "Choose an event type") NotificationType type,
            @NotNull(message = "Say whether it is on or off") Boolean enabled) {
    }

    private final NotificationService service;
    private final AppUserRepository users;

    public NotificationController(NotificationService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping
    public List<NotificationResponse> list(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                           @RequestParam(defaultValue = "30") int limit,
                                           Authentication auth) {
        return service.list(currentUserId(auth), unreadOnly, limit);
    }

    @GetMapping("/unread-count")
    public UnreadCount unreadCount(Authentication auth) {
        return new UnreadCount(service.unreadCount(currentUserId(auth)));
    }

    @PostMapping("/{id}/read")
    public NotificationResponse markRead(@PathVariable Long id, Authentication auth) {
        return service.markRead(currentUserId(auth), id);
    }

    @PostMapping("/read-all")
    public ReadAll markAllRead(Authentication auth) {
        return new ReadAll(service.markAllRead(currentUserId(auth)));
    }

    @GetMapping("/preferences")
    public List<NotificationPreferenceResponse> preferences(Authentication auth) {
        return service.getPreferences(currentUserId(auth));
    }

    @PutMapping("/preferences")
    public NotificationPreferenceResponse updatePreference(@Valid @RequestBody UpdatePreferenceRequest request,
                                                           Authentication auth) {
        return service.updatePreference(currentUserId(auth), request.type(), request.enabled());
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}