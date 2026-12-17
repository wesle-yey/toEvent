package com.wesleyey.toEvent;

import com.wesleyey.toEvent.DTOs.AuthenticationDTO;
import com.wesleyey.toEvent.DTOs.ChangePasswordDTO;
import com.wesleyey.toEvent.DTOs.ResetPasswordDTO;
import com.wesleyey.toEvent.DTOs.UserDTO;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordLengthValidationTest {

    private static final String EMOJI = "😀"; // 😀: 2 caracteres em Java, 4 bytes em UTF-8

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    // ----- Por que o limite existe -----

    @Test
    void bcryptRejectsPasswordsOver72Bytes() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

        assertDoesNotThrow(() -> encoder.encode("a".repeat(72)));
        assertThrows(IllegalArgumentException.class, () -> encoder.encode("a".repeat(73)));
    }

    // ----- Cadastro -----

    @Test
    void registerAcceptsPasswordAtMaximumLength() {
        UserDTO user = new UserDTO("Maria", "maria@exemplo.com", "a".repeat(64));

        assertTrue(validator.validate(user).isEmpty());
    }

    @Test
    void registerRejectsPasswordOverMaximumLength() {
        UserDTO user = new UserDTO("Maria", "maria@exemplo.com", "a".repeat(65));

        assertEquals(Set.of("A senha deve conter entre 8 e 64 caracteres."), messages(validator.validate(user)));
    }

    @Test
    void registerRejectsShortPasswordWithSameMessage() {
        UserDTO user = new UserDTO("Maria", "maria@exemplo.com", "a".repeat(7));

        assertEquals(Set.of("A senha deve conter entre 8 e 64 caracteres."), messages(validator.validate(user)));
    }

    @Test
    void registerRejectsPasswordUnderCharacterLimitButOver72Bytes() {
        String password = EMOJI.repeat(19); // 38 caracteres, mas 76 bytes
        assertTrue(password.length() <= 64);
        assertTrue(password.getBytes(StandardCharsets.UTF_8).length > 72);

        UserDTO user = new UserDTO("Maria", "maria@exemplo.com", password);

        assertFalse(validator.validate(user).isEmpty());
    }

    @Test
    void everyPasswordAcceptedAtRegisterCanBeHashed() {
        String password = "ç".repeat(36); // 36 caracteres e exatamente 72 bytes
        UserDTO user = new UserDTO("Maria", "maria@exemplo.com", password);

        assertTrue(validator.validate(user).isEmpty());
        assertDoesNotThrow(() -> new BCryptPasswordEncoder().encode(password));
    }

    // ----- Login -----

    @Test
    void loginAcceptsPasswordsUpTo72BytesFromOlderAccounts() {
        AuthenticationDTO login = new AuthenticationDTO("maria@exemplo.com", "a".repeat(72));

        assertTrue(validator.validate(login).isEmpty());
    }

    @Test
    void loginRejectsPasswordOver72Bytes() {
        AuthenticationDTO login = new AuthenticationDTO("maria@exemplo.com", "a".repeat(73));

        assertEquals(Set.of("E-mail ou senha inválidos."), messages(validator.validate(login)));
    }

    // ----- Redefinição de senha -----

    @Test
    void resetPasswordAcceptsPasswordAtMaximumLength() {
        ResetPasswordDTO reset = new ResetPasswordDTO("token-valido", "a".repeat(64));

        assertTrue(validator.validate(reset).isEmpty());
    }

    @Test
    void resetPasswordRejectsPasswordOverMaximumLength() {
        ResetPasswordDTO reset = new ResetPasswordDTO("token-valido", "a".repeat(65));

        assertEquals(Set.of("A nova senha deve ter entre 8 e 64 caracteres."), messages(validator.validate(reset)));
    }

    @Test
    void resetPasswordRejectsPasswordUnderCharacterLimitButOver72Bytes() {
        String password = EMOJI.repeat(19); // 38 caracteres, mas 76 bytes

        ResetPasswordDTO reset = new ResetPasswordDTO("token-valido", password);

        assertFalse(validator.validate(reset).isEmpty());
        assertTrue(messages(validator.validate(reset)).stream().anyMatch(message -> message.contains("longa demais")));
    }

    // ----- Troca de senha -----

    @Test
    void changePasswordAcceptsNewPasswordAtMaximumLength() {
        ChangePasswordDTO change = new ChangePasswordDTO("senha-atual", "a".repeat(64));

        assertTrue(validator.validate(change).isEmpty());
    }

    @Test
    void changePasswordRejectsNewPasswordOverMaximumLength() {
        ChangePasswordDTO change = new ChangePasswordDTO("senha-atual", "a".repeat(65));

        assertEquals(Set.of("A nova senha deve ter entre 8 e 64 caracteres."), messages(validator.validate(change)));
    }

    @Test
    void changePasswordRejectsNewPasswordOver72Bytes() {
        ChangePasswordDTO change = new ChangePasswordDTO("senha-atual", EMOJI.repeat(19));

        assertTrue(messages(validator.validate(change)).stream().anyMatch(message -> message.contains("longa demais")));
    }

    @Test
    void changePasswordRejectsCurrentPasswordOver72Bytes() {
        ChangePasswordDTO change = new ChangePasswordDTO("a".repeat(73), "novaSenha123");

        assertEquals(Set.of("Senha atual inválida."), messages(validator.validate(change)));
    }

    private static <T> Set<String> messages(Set<ConstraintViolation<T>> violations) {
        return violations.stream()
                .map(ConstraintViolation::getMessage)
                .collect(java.util.stream.Collectors.toSet());
    }
}
