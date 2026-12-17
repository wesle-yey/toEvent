package com.wesleyey.toEvent.services;

import com.wesleyey.toEvent.models.Event;
import com.wesleyey.toEvent.models.PushSubscription;
import com.wesleyey.toEvent.models.User;
import com.wesleyey.toEvent.repositories.EventRepository;
import com.wesleyey.toEvent.repositories.PushSubscriptionRepository;
import com.wesleyey.toEvent.repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private PushSubscriptionRepository pushSubscriptionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private EventRepository eventRepository;
    @Mock
    private WebPushService webPushService;
    @Mock
    private EmailService emailService;
    @Mock
    private EmailQuotaService emailQuotaService;
    @Mock
    private TokenService tokenService;

    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(
                pushSubscriptionRepository,
                userRepository,
                eventRepository,
                webPushService,
                emailService,
                emailQuotaService,
                tokenService
        );
    }

    @Test
    void optOutPush_disablesFlagAndDeactivatesSubscriptions() {
        User user = new User("Ana", "ana@example.com", "hash");
        user.setId("u1");
        user.setPushNotificationsEnabled(true);

        PushSubscription sub = new PushSubscription("u1", "https://fcm.googleapis.com/fcm/send/1", "p", "a", "UA");
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(pushSubscriptionRepository.findByUserIdAndActiveTrue("u1")).thenReturn(List.of(sub));

        notificationService.optOutPush("u1");

        assertFalse(user.isPushNotificationsEnabled());
        assertFalse(sub.isActive());
        verify(userRepository).save(user);
        verify(pushSubscriptionRepository).saveAll(List.of(sub));
    }

    @Test
    void optOutAllByToken_disablesPushAndEmail() {
        User user = new User("Ana", "ana@example.com", "hash");
        user.setId("u1");
        when(tokenService.validateOptOutToken("valid-token")).thenReturn("u1");
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(pushSubscriptionRepository.findByUserIdAndActiveTrue("u1")).thenReturn(List.of());

        notificationService.optOutAllByToken("valid-token");

        assertFalse(user.isPushNotificationsEnabled());
        assertFalse(user.isEmailNotificationsEnabled());
        verify(userRepository).save(user);
    }

    @Test
    void dispatchUpcomingReminders_sendsPushWhenEnabledAndMarksIdempotentDate() {
        LocalDate userToday = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        User user = new User("Ana", "ana@example.com", "hash");
        user.setId("u1");
        user.setEmailVerified(true);
        user.setPremium(true);
        user.setPushNotificationsEnabled(true);
        user.setDefaultReminderDaysBefore(1);
        user.setTimezone("America/Sao_Paulo");

        Event event = new Event("Consulta", "Dentista", "u1", userToday.plusDays(1));
        event.setId("e1");
        event.setNotifyEnabled(true);

        PushSubscription sub = new PushSubscription("u1", "https://fcm.googleapis.com/fcm/send/1", "p", "a", "UA");

        when(eventRepository.findUpcomingNotifiableEvents(any(), any())).thenReturn(List.of(event));
        when(userRepository.findAllById(any())).thenReturn(List.of(user));
        when(pushSubscriptionRepository.findByUserIdAndActiveTrue("u1")).thenReturn(List.of(sub));
        when(webPushService.sendNotification(eq(sub), anyMap())).thenReturn(WebPushService.PushSendStatus.SENT);

        int sent = notificationService.dispatchUpcomingReminders();

        assertEquals(1, sent);
        assertEquals(userToday, event.getLastNotifiedForDate());
        verify(eventRepository).save(event);
        verifyNoInteractions(emailService);
    }

    @Test
    void dispatchUpcomingReminders_freeUserDoesNotGetEarlyReminder() {
        LocalDate userToday = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        User user = new User("Ana", "ana@example.com", "hash");
        user.setId("u1");
        user.setEmailVerified(true);
        user.setPremium(false);
        user.setPushNotificationsEnabled(true);
        user.setDefaultReminderDaysBefore(1);
        user.setTimezone("America/Sao_Paulo");

        Event event = new Event("Consulta", "Dentista", "u1", userToday.plusDays(1));
        event.setId("e1");
        event.setNotifyEnabled(true);

        when(eventRepository.findUpcomingNotifiableEvents(any(), any())).thenReturn(List.of(event));
        when(userRepository.findAllById(any())).thenReturn(List.of(user));

        int sent = notificationService.dispatchUpcomingReminders();

        assertEquals(0, sent);
        verifyNoInteractions(webPushService, emailService);
        verify(eventRepository, never()).save(any(Event.class));
    }

    @Test
    void dispatchUpcomingReminders_freeUserGetsReminderOnEventDay() {
        LocalDate userToday = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        User user = new User("Ana", "ana@example.com", "hash");
        user.setId("u1");
        user.setEmailVerified(true);
        user.setPremium(false);
        user.setPushNotificationsEnabled(true);
        user.setDefaultReminderDaysBefore(7);
        user.setTimezone("America/Sao_Paulo");

        Event event = new Event("Consulta", "Dentista", "u1", userToday);
        event.setId("e1");
        event.setNotifyEnabled(true);

        PushSubscription sub = new PushSubscription("u1", "https://fcm.googleapis.com/fcm/send/1", "p", "a", "UA");

        when(eventRepository.findUpcomingNotifiableEvents(any(), any())).thenReturn(List.of(event));
        when(userRepository.findAllById(any())).thenReturn(List.of(user));
        when(pushSubscriptionRepository.findByUserIdAndActiveTrue("u1")).thenReturn(List.of(sub));
        when(webPushService.sendNotification(eq(sub), anyMap())).thenReturn(WebPushService.PushSendStatus.SENT);

        int sent = notificationService.dispatchUpcomingReminders();

        assertEquals(1, sent);
        assertEquals(userToday, event.getLastNotifiedForDate());
        verify(eventRepository).save(event);
    }

    @Test
    void newUserHasNotificationsDisabledByDefault() {
        User user = new User("Ana", "ana@example.com", "hash");

        assertFalse(user.isPushNotificationsEnabled());
        assertFalse(user.isEmailNotificationsEnabled());
    }

    @Test
    void subscribe_enablesPushAsOptIn() {
        User user = new User("Ana", "ana@example.com", "hash");
        user.setId("u1");
        assertFalse(user.isPushNotificationsEnabled());

        var dto = new com.wesleyey.toEvent.DTOs.PushSubscriptionDTO(
                "https://fcm.googleapis.com/fcm/send/1",
                new com.wesleyey.toEvent.DTOs.PushSubscriptionDTO.Keys("p256dh", "auth")
        );
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(webPushService.isAllowedPushEndpoint(dto.endpoint())).thenReturn(true);
        when(pushSubscriptionRepository.findByEndpoint(dto.endpoint())).thenReturn(Optional.empty());

        notificationService.subscribe("u1", dto, "UA");

        assertTrue(user.isPushNotificationsEnabled());
        verify(userRepository).save(user);
    }

    @Test
    void dispatchUpcomingReminders_skipsWhenUserOptedOutOfPushAndEmail() {
        LocalDate userToday = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        User user = new User("Ana", "ana@example.com", "hash");
        user.setId("u1");
        user.setEmailVerified(true);
        user.setPushNotificationsEnabled(false);
        user.setEmailNotificationsEnabled(false);

        Event event = new Event("Consulta", "Dentista", "u1", userToday);
        event.setId("e1");

        when(eventRepository.findUpcomingNotifiableEvents(any(), any())).thenReturn(List.of(event));
        when(userRepository.findAllById(any())).thenReturn(List.of(user));

        int sent = notificationService.dispatchUpcomingReminders();

        assertEquals(0, sent);
        verifyNoInteractions(webPushService, emailService);
    }
}
