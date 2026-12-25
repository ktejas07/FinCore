package com.fincore.notification;

import com.fincore.notification.NotificationDtos.*;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST controller for the customer notification center, preferences, and live test alerts.
 *
 * <p><b>Previous Flow:</b> HTTP requests from the React client ({@code frontend/src/api/notificationApi.js},
 * used by {@code AppShell} for unread badge polling and {@code NotificationsPage} for inbox,
 * preferences, and test sends) pass through {@code CorrelationIdFilter} and {@code SecurityConfig}'s
 * JWT resource server filter.
 *
 * <p><b>Current Responsibility:</b> Exposes {@code /api/notifications/**} endpoints protected by
 * {@code @PreAuthorize("hasRole('CUSTOMER')")}. Reads the authenticated customer ID from
 * {@code jwt.getSubject()} so users can only view/update their own notifications and preferences,
 * and validates request bodies with {@code @Valid}.
 *
 * <p><b>Next Flow:</b> Delegates every operation to {@link NotificationService} and returns JSON
 * DTOs (or lets {@code GlobalExceptionHandler} map errors such as {@code IllegalArgumentException}).
 */
@RestController
@RequestMapping("/api/notifications")
@PreAuthorize("hasRole('CUSTOMER')")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    // Lists up to 50 recent notifications (optionally filtered by EMAIL/SMS) plus delivery stats.
    @GetMapping
    public NotificationSummaryResponse getSummary(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(value = "channel", required = false, defaultValue = "ALL") String channel) {
        return notificationService.getSummary(Long.valueOf(jwt.getSubject()), channel);
    }

    // Lightweight endpoint polled by AppShell to display the unread notification badge count.
    @GetMapping("/unread-count")
    public Map<String, Long> getUnreadCount(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("unreadCount", notificationService.getUnreadCount(Long.valueOf(jwt.getSubject())));
    }

    // Marks a single notification owned by the authenticated customer as read.
    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markRead(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long notificationId) {
        return notificationService.markRead(Long.valueOf(jwt.getSubject()), notificationId);
    }

    // Marks all unread notifications for the customer as read in a single bulk UPDATE query.
    @PatchMapping("/read-all")
    public Map<String, Integer> markAllRead(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("updated", notificationService.markAllRead(Long.valueOf(jwt.getSubject())));
    }

    // Fetches (or lazily initializes with defaults) the customer's Email/SMS alert preferences.
    @GetMapping("/preferences")
    public NotificationPreferencesResponse getPreferences(@AuthenticationPrincipal Jwt jwt) {
        return notificationService.getPreferences(Long.valueOf(jwt.getSubject()));
    }

    // Persists updated Email/SMS opt-in toggles for login, account, and transaction alerts.
    @PutMapping("/preferences")
    public NotificationPreferencesResponse updatePreferences(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdatePreferencesRequest request) {
        return notificationService.updatePreferences(Long.valueOf(jwt.getSubject()), request);
    }

    // Triggers a synchronous test EMAIL or SMS send so users can verify active provider setup.
    @PostMapping("/test")
    public NotificationResponse sendTest(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody TestNotificationRequest request) {
        return notificationService.sendTestNotification(Long.valueOf(jwt.getSubject()), request.channel());
    }
}
