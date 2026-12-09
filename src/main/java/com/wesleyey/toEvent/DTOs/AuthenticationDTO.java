package com.wesleyey.toEvent.DTOs;

import com.wesleyey.toEvent.validation.MaxUtf8Bytes;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record AuthenticationDTO(
        @NotBlank @Email String email,
        // No login o limite é o do BCrypt (72 bytes), e não os 64 caracteres do cadastro:
        // contas criadas antes desse limite podem ter senhas de até 72 bytes
        @NotBlank @MaxUtf8Bytes(value = 72, message = "E-mail ou senha inválidos.") String password
) {
}
