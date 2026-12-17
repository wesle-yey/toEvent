package com.wesleyey.toEvent.DTOs;


import com.wesleyey.toEvent.validation.MaxUtf8Bytes;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class UserDTO {
    @NotBlank(message = "O nome é obrigatório.")
    @Size(min = 3, max=100, message = "O nome deve conter entre {min} e {max} letras.")
    String name;

    @NotBlank(message = "O email é obrigatório.")
    @Email(message = "Insira um email válido.")
    String email;

    // O BCrypt recusa mais de 72 bytes: o @Size limita os caracteres e o @MaxUtf8Bytes
    // garante o limite em bytes quando a senha tem acentos ou emojis
    @NotBlank(message = "A senha é obrigatória.")
    @Size(min = 8, max = 64, message = "A senha deve conter entre {min} e {max} caracteres.")
    @MaxUtf8Bytes(value = 72, message = "A senha é longa demais. Use menos caracteres especiais ou emojis.")
    String password;

public UserDTO(@NotBlank String name,
               @NotBlank @Email String email,
               @NotBlank @Size(min = 8, max = 64) String password) {
    this.name = name;
    this.email = email;
    this.password = password;

}
}
