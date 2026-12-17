package com.wesleyey.toEvent.DTOs;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PushSubscriptionDTO(
        @NotBlank(message = "Endpoint de notificação é obrigatório.")
        @Size(max = 2048, message = "Endpoint inválido.")
        String endpoint,

        @NotNull(message = "Chaves de inscrição são obrigatórias.")
        @Valid
        Keys keys
) {
    public record Keys(
            @NotBlank(message = "Chave p256dh é obrigatória.")
            @Size(max = 256)
            String p256dh,

            @NotBlank(message = "Chave auth é obrigatória.")
            @Size(max = 128)
            String auth
    ) {
    }
}
