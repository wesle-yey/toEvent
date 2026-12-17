package com.wesleyey.toEvent.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Limita o tamanho de um texto em bytes UTF-8, e não em caracteres.
 * O @Size conta caracteres, mas letras acentuadas e emojis ocupam de 2 a 4 bytes,
 * e o BCrypt recusa senhas com mais de 72 bytes.
 */
@Documented
@Constraint(validatedBy = MaxUtf8BytesValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface MaxUtf8Bytes {

    int value();

    String message() default "O texto ultrapassa {value} bytes.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
