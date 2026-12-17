package com.wesleyey.toEvent.DTOs;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record UserPreferencesDTO(
        @Size(min = 2, max = 80, message = "O nome deve ter entre 2 e 80 caracteres.")
        String name,
        Boolean pushNotificationsEnabled,
        Boolean emailNotificationsEnabled,
        @Min(value = 0, message = "A antecedência mínima é 0 dias.")
        @Max(value = 30, message = "A antecedência máxima é 30 dias.")
        Integer defaultReminderDaysBefore,
        @Size(max = 64, message = "Fuso horário inválido.")
        String timezone
) {
}
