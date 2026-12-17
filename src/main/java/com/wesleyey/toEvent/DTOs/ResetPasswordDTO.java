package com.wesleyey.toEvent.DTOs;

import com.wesleyey.toEvent.validation.MaxUtf8Bytes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordDTO(
        @NotBlank(message = "Token de redefinição obrigatório.")
        String token,

        @NotBlank(message = "Informe a nova senha.")
        @Size(min = 8, max = 64, message = "A nova senha deve ter entre {min} e {max} caracteres.")
        @MaxUtf8Bytes(value = 72, message = "A nova senha é longa demais. Use menos caracteres especiais ou emojis.")
        String newPassword
) {
}
