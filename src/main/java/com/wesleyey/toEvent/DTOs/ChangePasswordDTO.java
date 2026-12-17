package com.wesleyey.toEvent.DTOs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordDTO(
        @NotBlank(message = "Informe a senha atual.")
        String currentPassword,
        @NotBlank(message = "Informe a nova senha.")
        @Size(min = 8, max = 128, message = "A nova senha deve ter entre 8 e 128 caracteres.")
        String newPassword
) {
}
