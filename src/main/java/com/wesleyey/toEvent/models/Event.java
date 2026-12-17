package com.wesleyey.toEvent.models;

import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

@Data
@NoArgsConstructor
@Document(collection = "events")
public class Event {
    @Id
    private String id;

    private String eventName;

    private String description;

    @Indexed
    private LocalDate eventDate;

    private LocalTime eventTime;

    @Indexed
    private String userId;

    // Opt-out por evento: depois de ativar as notificações na conta, os novos eventos lembram por padrão
    private boolean notifyEnabled = true;

    // Antecedência opcional do lembrete em dias (null = usa o padrão da conta)
    private Integer reminderDaysBefore;

    // Idempotência para não disparar mais de uma notificação para a mesma data-alvo
    private LocalDate lastNotifiedForDate;

    private Instant lastNotifiedAt;

    public Event(String eventName, String description, String userId, LocalDate eventDate) {
        this.eventName = eventName;
        this.description = description;
        this.userId = userId;
        this.eventDate = eventDate;
    }

    public Event(String eventName, String description, String userId, LocalDate eventDate,
                 LocalTime eventTime, boolean notifyEnabled, Integer reminderDaysBefore) {
        this.eventName = eventName;
        this.description = description;
        this.userId = userId;
        this.eventDate = eventDate;
        this.eventTime = eventTime;
        this.notifyEnabled = notifyEnabled;
        this.reminderDaysBefore = reminderDaysBefore;
    }
}
