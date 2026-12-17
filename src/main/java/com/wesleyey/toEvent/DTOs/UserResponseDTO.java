package com.wesleyey.toEvent.DTOs;

import java.time.Instant;

public record UserResponseDTO(
        String name,
        String email,
        boolean premium,
        String premiumPlan,
        Instant premiumExpiresAt,
        boolean cancelAtPeriodEnd,
        boolean pushNotificationsEnabled,
        boolean emailNotificationsEnabled,
        int defaultReminderDaysBefore,
        String timezone
) {
    public UserResponseDTO(String name, String email) {
        this(name, email, false, null, null, false, false, false, 1, "America/Sao_Paulo");
    }
}
