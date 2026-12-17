package com.wesleyey.toEvent.DTOs;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalTime;

@Data
@NoArgsConstructor
public class EventDTO {

    @NotBlank
    @Size(max = 120)
    private String eventName;

    @Size(max = 500)
    private String description;

    @NotNull
    private LocalDate eventDate;

    private LocalTime eventTime;

    private Boolean notifyEnabled;

    @Min(0)
    @Max(30)
    private Integer reminderDaysBefore;

    public EventDTO(String eventName, String description, LocalDate eventDate) {
        this.eventName = eventName;
        this.description = description;
        this.eventDate = eventDate;
    }
}
