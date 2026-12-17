package com.wesleyey.toEvent.services;

import com.wesleyey.toEvent.DTOs.PushSubscriptionDTO;
import com.wesleyey.toEvent.exception.UserNotFoundException;
import com.wesleyey.toEvent.models.Event;
import com.wesleyey.toEvent.models.PushSubscription;
import com.wesleyey.toEvent.models.User;
import com.wesleyey.toEvent.repositories.EventRepository;
import com.wesleyey.toEvent.repositories.PushSubscriptionRepository;
import com.wesleyey.toEvent.repositories.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class NotificationService {

    private static final Logger logger = LoggerFactory.getLogger(NotificationService.class);
    private static final ZoneId DEFAULT_ZONE = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PushSubscriptionRepository pushSubscriptionRepository;
    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final WebPushService webPushService;
    private final EmailService emailService;
    private final EmailQuotaService emailQuotaService;
    private final TokenService tokenService;

    public NotificationService(
            PushSubscriptionRepository pushSubscriptionRepository,
            UserRepository userRepository,
            EventRepository eventRepository,
            WebPushService webPushService,
            EmailService emailService,
            EmailQuotaService emailQuotaService,
            TokenService tokenService) {
        this.pushSubscriptionRepository = pushSubscriptionRepository;
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.webPushService = webPushService;
        this.emailService = emailService;
        this.emailQuotaService = emailQuotaService;
        this.tokenService = tokenService;
    }

    public Map<String, Object> getStatus(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User id " + userId + " not found"));
        long activeCount = pushSubscriptionRepository.countByUserIdAndActiveTrue(userId);
        return Map.of(
                "vapidConfigured", webPushService.isConfigured(),
                "pushNotificationsEnabled", user.isPushNotificationsEnabled(),
                "emailNotificationsEnabled", user.isEmailNotificationsEnabled(),
                "defaultReminderDaysBefore", user.getDefaultReminderDaysBefore(),
                "activeSubscriptionsCount", activeCount
        );
    }

    public void subscribe(String userId, PushSubscriptionDTO dto, String userAgent) {
        if (!webPushService.isAllowedPushEndpoint(dto.endpoint())) {
            throw new IllegalArgumentException("Endpoint de notificação push inválido ou não permitido.");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User id " + userId + " not found"));

        PushSubscription subscription = pushSubscriptionRepository.findByEndpoint(dto.endpoint().trim())
                .orElseGet(() -> new PushSubscription(
                        userId,
                        dto.endpoint().trim(),
                        dto.keys().p256dh().trim(),
                        dto.keys().auth().trim(),
                        truncateUserAgent(userAgent)
                ));

        subscription.setUserId(userId);
        subscription.setP256dh(dto.keys().p256dh().trim());
        subscription.setAuth(dto.keys().auth().trim());
        subscription.setUserAgent(truncateUserAgent(userAgent));
        subscription.setActive(true);
        pushSubscriptionRepository.save(subscription);

        if (!user.isPushNotificationsEnabled()) {
            user.setPushNotificationsEnabled(true);
            userRepository.save(user);
        }
    }

    public void unsubscribe(String userId, String endpoint) {
        if (endpoint != null && !endpoint.isBlank()) {
            pushSubscriptionRepository.deleteByEndpointAndUserId(endpoint.trim(), userId);
        } else {
            pushSubscriptionRepository.deleteByUserId(userId);
        }
    }

    public void optOutPush(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User id " + userId + " not found"));
        user.setPushNotificationsEnabled(false);
        userRepository.save(user);

        List<PushSubscription> subscriptions = pushSubscriptionRepository.findByUserIdAndActiveTrue(userId);
        if (!subscriptions.isEmpty()) {
            subscriptions.forEach(sub -> sub.setActive(false));
            pushSubscriptionRepository.saveAll(subscriptions);
        }
    }

    public void optOutAllByToken(String token) {
        String userId = tokenService.validateOptOutToken(token);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User id " + userId + " not found"));
        user.setPushNotificationsEnabled(false);
        user.setEmailNotificationsEnabled(false);
        userRepository.save(user);

        List<PushSubscription> subscriptions = pushSubscriptionRepository.findByUserIdAndActiveTrue(userId);
        if (!subscriptions.isEmpty()) {
            subscriptions.forEach(sub -> sub.setActive(false));
            pushSubscriptionRepository.saveAll(subscriptions);
        }
    }

    public Map<String, Object> sendTestNotification(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User id " + userId + " not found"));

        if (!user.isPushNotificationsEnabled()) {
            return Map.of(
                    "sent", 0,
                    "message", "As notificações push estão desativadas na sua conta."
            );
        }

        List<PushSubscription> subscriptions = pushSubscriptionRepository.findByUserIdAndActiveTrue(userId);
        if (subscriptions.isEmpty()) {
            return Map.of(
                    "sent", 0,
                    "message", "Nenhum navegador inscrito para push nesta conta."
            );
        }

        Map<String, Object> payload = Map.of(
                "title", "toEvent — Teste de notificação",
                "body", "Tudo certo! Você receberá lembretes dos seus próximos eventos aqui.",
                "url", "/dashboard"
        );

        int delivered = sendToUserSubscriptions(subscriptions, payload);
        return Map.of(
                "sent", delivered,
                "simulated", !webPushService.isConfigured(),
                "message", delivered > 0
                        ? "Notificação de teste enviada com sucesso."
                        : "Não foi possível entregar para os navegadores inscritos."
        );
    }

    public int dispatchUpcomingReminders() {
        LocalDate utcToday = LocalDate.now(ZoneId.of("UTC"));
        List<Event> candidates = eventRepository.findUpcomingNotifiableEvents(
                utcToday.minusDays(1),
                utcToday.plusDays(31)
        );
        if (candidates.isEmpty()) {
            return 0;
        }

        Set<String> userIds = candidates.stream()
                .map(Event::getUserId)
                .collect(Collectors.toSet());
        Map<String, User> usersById = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        int notificationsDispatched = 0;
        for (Event event : candidates) {
            User user = usersById.get(event.getUserId());
            if (user == null || !user.isEmailVerified()) {
                continue;
            }
            if (!user.isPushNotificationsEnabled() && !user.isEmailNotificationsEnabled()) {
                continue;
            }

            ZoneId zone = resolveZone(user.getTimezone());
            LocalDate userToday = LocalDate.now(zone);
            if (userToday.equals(event.getLastNotifiedForDate())) {
                continue;
            }

            int daysBefore = event.getReminderDaysBefore() != null
                    ? event.getReminderDaysBefore()
                    : user.getDefaultReminderDaysBefore();
            // Lembretes antecipados são recurso Premium; no plano gratuito só lembra no dia do evento
            if (!user.isPremium()) {
                daysBefore = 0;
            }
            LocalDate reminderDate = event.getEventDate().minusDays(Math.max(0, daysBefore));

            boolean shouldNotifyToday = userToday.equals(reminderDate) || userToday.equals(event.getEventDate());
            if (!shouldNotifyToday) {
                continue;
            }

            boolean delivered = false;
            if (user.isPushNotificationsEnabled()) {
                List<PushSubscription> subscriptions = pushSubscriptionRepository.findByUserIdAndActiveTrue(user.getId());
                if (!subscriptions.isEmpty()) {
                    String whenLabel = userToday.equals(event.getEventDate())
                            ? "é hoje"
                            : "acontece em " + event.getEventDate().format(DATE_FORMATTER);
                    String body = event.getEventName() + " " + whenLabel +
                            (event.getEventTime() != null ? " às " + event.getEventTime() : "") + ".";

                    Map<String, Object> payload = new HashMap<>();
                    payload.put("title", "Lembrete: " + event.getEventName());
                    payload.put("body", body);
                    payload.put("url", "/dashboard");
                    payload.put("eventId", event.getId());

                    delivered = sendToUserSubscriptions(subscriptions, payload) > 0;
                }
            }

            if (!delivered && user.isEmailNotificationsEnabled() && emailQuotaService.tryReserveSend()) {
                String optOutToken = tokenService.generateOptOutToken(user.getId());
                emailService.sendEventReminderEmail(
                        user.getEmail(),
                        user.getName(),
                        event.getEventName(),
                        event.getEventDate(),
                        event.getEventTime(),
                        optOutToken
                );
                delivered = true;
            }

            if (delivered) {
                event.setLastNotifiedForDate(userToday);
                event.setLastNotifiedAt(Instant.now());
                eventRepository.save(event);
                notificationsDispatched++;
            }
        }

        if (notificationsDispatched > 0) {
            logger.info("Lembretes disparados nesta execução: {}", notificationsDispatched);
        }
        return notificationsDispatched;
    }

    private int sendToUserSubscriptions(List<PushSubscription> subscriptions, Map<String, Object> payload) {
        int delivered = 0;
        for (PushSubscription subscription : subscriptions) {
            WebPushService.PushSendStatus status = webPushService.sendNotification(subscription, payload);
            if (status == WebPushService.PushSendStatus.SENT || status == WebPushService.PushSendStatus.SIMULATED) {
                subscription.setLastUsedAt(Instant.now());
                pushSubscriptionRepository.save(subscription);
                delivered++;
            } else if (status == WebPushService.PushSendStatus.EXPIRED_SUBSCRIPTION) {
                subscription.setActive(false);
                pushSubscriptionRepository.save(subscription);
            }
        }
        return delivered;
    }

    private ZoneId resolveZone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            return DEFAULT_ZONE;
        }
        try {
            return ZoneId.of(timezone.trim());
        } catch (Exception ex) {
            return DEFAULT_ZONE;
        }
    }

    private static String truncateUserAgent(String userAgent) {
        if (userAgent == null) return null;
        return userAgent.length() > 240 ? userAgent.substring(0, 240) : userAgent;
    }
}
