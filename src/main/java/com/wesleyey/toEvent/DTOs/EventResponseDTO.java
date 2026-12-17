package com.wesleyey.toEvent.DTOs;

import java.time.LocalDate;
import java.time.LocalTime;

public record EventResponseDTO(
        String id,
        String eventName,
        String description,
        LocalDate eventDate,
        LocalTime eventTime,
        boolean notifyEnabled,
        Integer reminderDaysBefore
) {
    public EventResponseDTO(String id, String eventName, String description, LocalDate eventDate) {
        this(id, eventName, description, eventDate, null, true, null);
    }
}
