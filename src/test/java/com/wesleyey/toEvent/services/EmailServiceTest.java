package com.wesleyey.toEvent.services;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailServiceTest {

    private static final String VERIFICATION_URL = "https://to-event.vercel.app/verify-email?token=abc";

    // Sem chave do Brevo: nenhum e-mail é enviado, só montamos o HTML
    private final EmailService emailService =
            new EmailService("", "", "toEvent", "https://to-event.vercel.app");

    @Test
    void escapesHtmlInUserName() {
        String maliciousName = "<a href=\"https://site-falso\">Clique</a>";

        String html = emailService.buildVerificationEmailHtml(maliciousName, VERIFICATION_URL);

        assertFalse(html.contains("<a href=\"https://site-falso\">"),
                "O nome do usuário não pode virar um link de verdade no e-mail");
        assertTrue(html.contains("&lt;a href=&quot;https://site-falso&quot;&gt;Clique&lt;/a&gt;"),
                "O nome deve aparecer escapado, como texto");
    }

    @Test
    void escapesScriptTagsInUserName() {
        String html = emailService.buildVerificationEmailHtml("<script>alert(1)</script>", VERIFICATION_URL);

        assertFalse(html.contains("<script>"));
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
    }

    @Test
    void keepsRegularNameReadable() {
        String html = emailService.buildVerificationEmailHtml("Maria Silva", VERIFICATION_URL);

        assertTrue(html.contains("Olá, Maria Silva!"));
    }

    @Test
    void usesDefaultNameWhenBlank() {
        String html = emailService.buildVerificationEmailHtml("   ", VERIFICATION_URL);

        assertTrue(html.contains("Olá, Usuário!"));
    }

    @Test
    void keepsVerificationLinkWorking() {
        String html = emailService.buildVerificationEmailHtml("Maria", VERIFICATION_URL);

        assertTrue(html.contains("href=\"" + VERIFICATION_URL + "\""));
    }
}
