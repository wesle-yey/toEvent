package com.wesleyey.toEvent.controllers;

import com.wesleyey.toEvent.DTOs.PushSubscriptionDTO;
import com.wesleyey.toEvent.models.User;
import com.wesleyey.toEvent.services.NotificationService;
import com.wesleyey.toEvent.services.WebPushService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final WebPushService webPushService;
    private final String cronSecret;

    public NotificationController(
            NotificationService notificationService,
            WebPushService webPushService,
            @Value("${notifications.cron.secret:}") String cronSecret) {
        this.notificationService = notificationService;
        this.webPushService = webPushService;
        this.cronSecret = cronSecret != null ? cronSecret.trim() : "";
    }

    @GetMapping("/vapid-public-key")
    public Map<String, Object> getVapidPublicKey() {
        return Map.of(
                "configured", webPushService.isConfigured(),
                "publicKey", webPushService.getPublicKey()
        );
    }

    @GetMapping("/status")
    public Map<String, Object> getStatus(@AuthenticationPrincipal User user) {
        return notificationService.getStatus(user.getId());
    }

    @PostMapping("/push/subscribe")
    public ResponseEntity<Map<String, String>> subscribe(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid PushSubscriptionDTO dto,
            @RequestHeader(value = "User-Agent", required = false) String userAgent) {
        notificationService.subscribe(user.getId(), dto, userAgent);
        return ResponseEntity.ok(Map.of("message", "Notificações push ativadas neste navegador."));
    }

    @DeleteMapping("/push/subscribe")
    public ResponseEntity<Void> unsubscribe(
            @AuthenticationPrincipal User user,
            @RequestParam(required = false) String endpoint) {
        notificationService.unsubscribe(user.getId(), endpoint);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/push/opt-out")
    public ResponseEntity<Map<String, String>> optOutPush(@AuthenticationPrincipal User user) {
        notificationService.optOutPush(user.getId());
        return ResponseEntity.ok(Map.of(
                "message", "Notificações push desativadas na sua conta."
        ));
    }

    @PostMapping("/test")
    public ResponseEntity<Map<String, Object>> sendTest(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(notificationService.sendTestNotification(user.getId()));
    }

    @PostMapping("/opt-out")
    public ResponseEntity<Map<String, String>> optOutByToken(@RequestBody Map<String, String> body) {
        String token = body != null ? body.get("token") : null;
        notificationService.optOutAllByToken(token);
        return ResponseEntity.ok(Map.of(
                "message", "Você optou por não receber mais lembretes de eventos do toEvent."
        ));
    }

    @PostMapping("/dispatch")
    public ResponseEntity<Map<String, Object>> dispatchReminders(
            @RequestHeader(value = "X-Cron-Secret", required = false) String providedSecret) {
        if (cronSecret.isEmpty() || providedSecret == null
                || !MessageDigest.isEqual(
                        cronSecret.getBytes(StandardCharsets.UTF_8),
                        providedSecret.trim().getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "FORBIDDEN", "message", "Segredo de agendamento inválido."));
        }
        int sent = notificationService.dispatchUpcomingReminders();
        return ResponseEntity.ok(Map.of("dispatched", sent));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleIllegalArgument(IllegalArgumentException ex) {
        return Map.of("error", "INVALID_SUBSCRIPTION", "message", ex.getMessage());
    }
}
