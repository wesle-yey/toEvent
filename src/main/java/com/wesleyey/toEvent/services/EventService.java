package com.wesleyey.toEvent.services;

import com.wesleyey.toEvent.DTOs.EventDTO;
import com.wesleyey.toEvent.DTOs.EventResponseDTO;
import com.wesleyey.toEvent.exception.EventLimitExceededException;
import com.wesleyey.toEvent.exception.PremiumFeatureRequiredException;
import com.wesleyey.toEvent.models.Event;
import com.wesleyey.toEvent.models.User;
import com.wesleyey.toEvent.repositories.EventRepository;
import com.wesleyey.toEvent.repositories.UserRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class EventService {

    public static final int FREE_EVENT_LIMIT = 5;

    private final EventRepository eventRepository;
    private final UserRepository userRepository;

    public EventService(EventRepository eventRepository, UserRepository userRepository) {
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
    }

    public List<EventResponseDTO> getAllEventsByUser(String userId) {
        return eventRepository.getAllByUserId(userId).stream()
                .map(EventService::toResponseDto)
                .toList();
    }

    public Optional<EventResponseDTO> getEventByIdAndUser(String eventId, String userId) {
        return eventRepository.findByIdAndUserId(eventId, userId)
                .map(EventService::toResponseDto);
    }

    public EventResponseDTO addEvent(EventDTO eventDTO, String userId) {
        User user = userRepository.findById(userId).orElse(null);
        boolean isPremium = user != null && user.isPremium();

        if (!isPremium) {
            long currentCount = eventRepository.countByUserId(userId);
            if (currentCount >= FREE_EVENT_LIMIT) {
                throw new EventLimitExceededException(
                        "Limite de " + FREE_EVENT_LIMIT + " eventos gratuitos atingido. Faça upgrade para o plano Premium.");
            }
        }
        ensureCanUseEarlyReminder(isPremium, eventDTO.getReminderDaysBefore());
        boolean notifyEnabled = eventDTO.getNotifyEnabled() == null || eventDTO.getNotifyEnabled();
        Event event = new Event(
                eventDTO.getEventName(),
                eventDTO.getDescription(),
                userId,
                eventDTO.getEventDate(),
                eventDTO.getEventTime(),
                notifyEnabled,
                eventDTO.getReminderDaysBefore()
        );
        eventRepository.save(event);
        return toResponseDto(event);
    }

    public Optional<EventResponseDTO> updateEvent(String eventId, EventDTO eventDTO, String userId) {
        Optional<Event> existing = eventRepository.findByIdAndUserId(eventId, userId);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        Event event = existing.get();
        Integer requestedReminderDays = eventDTO.getReminderDaysBefore();
        if (requestedReminderDays != null && requestedReminderDays > 0) {
            boolean isPremium = userRepository.findById(userId).map(User::isPremium).orElse(false);
            ensureCanUseEarlyReminder(isPremium, requestedReminderDays);
        }
        boolean dateChanged = !eventDTO.getEventDate().equals(event.getEventDate());
        event.setEventName(eventDTO.getEventName());
        event.setDescription(eventDTO.getDescription());
        event.setEventDate(eventDTO.getEventDate());
        event.setEventTime(eventDTO.getEventTime());
        if (eventDTO.getNotifyEnabled() != null) {
            event.setNotifyEnabled(eventDTO.getNotifyEnabled());
        }
        event.setReminderDaysBefore(eventDTO.getReminderDaysBefore());
        if (dateChanged) {
            event.setLastNotifiedForDate(null);
        }
        eventRepository.save(event);
        return Optional.of(toResponseDto(event));
    }

    public boolean deleteEventByIdAndUser(String eventId, String userId) {
        Optional<Event> event = eventRepository.findByIdAndUserId(eventId, userId);
        if (event.isPresent()) {
            eventRepository.deleteByIdAndUserId(eventId, userId);
            return true;
        }
        return false;
    }

    private static void ensureCanUseEarlyReminder(boolean isPremium, Integer reminderDaysBefore) {
        if (!isPremium && reminderDaysBefore != null && reminderDaysBefore > 0) {
            throw new PremiumFeatureRequiredException(
                    "Lembretes antecipados são um recurso Premium. No plano gratuito, o lembrete é enviado no dia do evento.");
        }
    }

    public static EventResponseDTO toResponseDto(Event event) {
        return new EventResponseDTO(
                event.getId(),
                event.getEventName(),
                event.getDescription(),
                event.getEventDate(),
                event.getEventTime(),
                event.isNotifyEnabled(),
                event.getReminderDaysBefore()
        );
    }
}
