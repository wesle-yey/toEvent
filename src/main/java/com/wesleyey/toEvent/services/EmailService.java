package com.wesleyey.toEvent.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Service
public class EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);
    private static final String BREVO_API_URL = "https://api.brevo.com/v3/smtp/email";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    private final String brevoApiKey;
    private final String senderEmail;
    private final String senderName;
    private final String frontendUrl;
    private volatile HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public EmailService(
            @Value("${brevo.api.key:}") String brevoApiKey,
            @Value("${brevo.sender.email:}") String senderEmail,
            @Value("${brevo.sender.name:toEvent}") String senderName,
            @Value("${app.frontend.url:https://to-event.vercel.app}") String frontendUrl) {
        this.brevoApiKey = brevoApiKey != null ? brevoApiKey.trim() : "";
        this.senderEmail = senderEmail != null ? senderEmail.trim() : "";
        this.senderName = (senderName != null && !senderName.isBlank()) ? senderName.trim() : "toEvent";
        this.frontendUrl = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
        this.objectMapper = new ObjectMapper();
    }

    private HttpClient getHttpClient() {
        HttpClient client = this.httpClient;
        if (client == null) {
            synchronized (this) {
                client = this.httpClient;
                if (client == null) {
                    client = HttpClient.newBuilder()
                            .connectTimeout(Duration.ofSeconds(10))
                            .build();
                    this.httpClient = client;
                }
            }
        }
        return client;
    }

    public void sendVerificationEmail(String toEmail, String userName, String token) {
        String verificationUrl = frontendUrl + "/verify-email?token=" + token;
        String htmlContent = buildVerificationEmailHtml(userName, verificationUrl);
        sendBrevoEmail(
                toEmail,
                userName,
                "Confirme seu e-mail - toEvent",
                htmlContent,
                "Link de ativação: " + verificationUrl
        );
    }

    public void sendPasswordResetEmail(String toEmail, String userName, String token) {
        String resetUrl = frontendUrl + "/reset-password?token=" + token;
        String htmlContent = buildPasswordResetEmailHtml(userName, resetUrl);
        sendBrevoEmail(
                toEmail,
                userName,
                "Redefinição de senha - toEvent",
                htmlContent,
                "Link de redefinição: " + resetUrl
        );
    }

    public void sendEventReminderEmail(String toEmail, String userName, String eventName,
                                       LocalDate eventDate, LocalTime eventTime, String optOutToken) {
        String dashboardUrl = frontendUrl + "/dashboard";
        String optOutUrl = frontendUrl + "/opt-out?token=" + optOutToken;
        String htmlContent = buildReminderEmailHtml(userName, eventName, eventDate, eventTime, dashboardUrl, optOutUrl);
        sendBrevoEmail(
                toEmail,
                userName,
                "Lembrete de evento: " + eventName + " - toEvent",
                htmlContent,
                "Lembrete para evento '" + eventName + "' em " + eventDate + " (opt-out: " + optOutUrl + ")"
        );
    }

    private void sendBrevoEmail(String toEmail, String userName, String subject, String htmlContent, String devDetail) {
        if (brevoApiKey.isEmpty() || senderEmail.isEmpty()) {
            logger.info("==================================================================");
            logger.info("[DEV/TEST] BREVO_API_KEY ou BREVO_SENDER_EMAIL não configurados. Simulação de envio:");
            logger.info("Destinatário: {}", toEmail);
            logger.info("Assunto: {}", subject);
            logger.info("{}", devDetail);
            logger.info("==================================================================");
            return;
        }

        try {
            Map<String, Object> payload = Map.of(
                    "sender", Map.of(
                            "name", senderName,
                            "email", senderEmail
                    ),
                    "to", List.of(Map.of(
                            "email", toEmail,
                            "name", (userName != null && !userName.isBlank()) ? userName : "Usuário"
                    )),
                    "subject", subject,
                    "htmlContent", htmlContent
            );

            String requestBody = objectMapper.writeValueAsString(payload);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BREVO_API_URL))
                    .header("api-key", brevoApiKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = getHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                logger.info("E-mail '{}' enviado com sucesso para {} via Brevo HTTP API. Status: {}", subject, toEmail, response.statusCode());
            } else {
                logger.error("Falha ao enviar e-mail '{}' via Brevo HTTP API para {}. Status: {}, Resposta: {}", subject, toEmail, response.statusCode(), response.body());
            }
        } catch (Exception ex) {
            logger.error("Erro inesperado ao enviar e-mail '{}' via Brevo HTTP API para {}: {}", subject, toEmail, ex.getMessage(), ex);
        }
    }

    // Visível no pacote para os testes (EmailServiceTest)
    String buildVerificationEmailHtml(String userName, String verificationUrl) {
        String name = (userName != null && !userName.isBlank()) ? userName : "Usuário";
        return """
                <!DOCTYPE html>
                <html lang="pt-BR">
                <head>
                    <meta charset="UTF-8">
                    <title>Confirme seu e-mail</title>
                </head>
                <body style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; background-color: #f8fafc; margin: 0; padding: 24px; color: #1e293b;">
                    <div style="max-width: 560px; margin: 0 auto; background-color: #ffffff; border-radius: 12px; padding: 32px; border: 1px solid #e2e8f0; box-shadow: 0 4px 6px -1px rgba(0, 0, 0, 0.05);">
                        <div style="margin-bottom: 24px; text-align: center;">
                            <span style="display: inline-block; background-color: #bdeacb; color: #264e32; font-weight: 800; font-size: 20px; width: 40px; height: 40px; line-height: 40px; border-radius: 10px; text-align: center;">t</span>
                            <h2 style="margin: 12px 0 0 0; color: #0f172a; font-size: 22px;">toEvent</h2>
                        </div>
                        <h3 style="color: #0f172a; margin-top: 0;">Olá, %s!</h3>
                        <p style="font-size: 15px; line-height: 1.6; color: #475569;">
                            Obrigado por criar sua conta no <strong>toEvent</strong>. Para começar a organizar seus eventos e ter acesso ao sistema, confirme seu endereço de e-mail clicando no botão abaixo:
                        </p>
                        <div style="text-align: center; margin: 32px 0;">
                            <a href="%s" style="background-color: #bdeacb; color: #264832; text-decoration: none; padding: 12px 28px; border-radius: 8px; font-weight: 600; font-size: 15px; display: inline-block; box-shadow: 0 5px 14px rgba(74, 145, 91, 0.15);">
                                Confirmar meu e-mail
                            </a>
                        </div>
                        <p style="font-size: 13px; line-height: 1.5; color: #64748b;">
                            Se o botão não funcionar, copie e cole o seguinte link no seu navegador:<br>
                            <a href="%s" style="color: #166534; word-break: break-all;">%s</a>
                        </p>
                        <hr style="border: none; border-top: 1px solid #e2e8f0; margin: 24px 0;">
                        <p style="font-size: 12px; color: #94a3b8; text-align: center; margin: 0;">
                            Este link é válido por 24 horas. Se você não solicitou este cadastro no toEvent, pode ignorar esta mensagem com segurança.
                        </p>
                    </div>
                </body>
                </html>
                """.formatted(HtmlUtils.htmlEscape(name, "UTF-8"), verificationUrl, verificationUrl, verificationUrl);
    }

    private String buildPasswordResetEmailHtml(String userName, String resetUrl) {
        String name = (userName != null && !userName.isBlank()) ? userName : "Usuário";
        return """
                <!DOCTYPE html>
                <html lang="pt-BR">
                <head>
                    <meta charset="UTF-8">
                    <title>Redefinição de senha</title>
                </head>
                <body style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; background-color: #f8fafc; margin: 0; padding: 24px; color: #1e293b;">
                    <div style="max-width: 560px; margin: 0 auto; background-color: #ffffff; border-radius: 12px; padding: 32px; border: 1px solid #e2e8f0;">
                        <h2 style="margin-top: 0; color: #0f172a;">Olá, %s!</h2>
                        <p style="font-size: 15px; line-height: 1.6; color: #475569;">
                            Recebemos um pedido para redefinir a senha da sua conta no <strong>toEvent</strong>. Clique abaixo para escolher uma nova senha:
                        </p>
                        <div style="text-align: center; margin: 28px 0;">
                            <a href="%s" style="background-color: #bdeacb; color: #264832; text-decoration: none; padding: 12px 28px; border-radius: 8px; font-weight: 600; font-size: 15px; display: inline-block;">
                                Redefinir senha
                            </a>
                        </div>
                        <p style="font-size: 13px; color: #64748b;">
                            Este link expira em 1 hora. Se não foi você quem pediu, ignore este e-mail.
                        </p>
                    </div>
                </body>
                </html>
                """.formatted(HtmlUtils.htmlEscape(name), resetUrl);
    }

    private String buildReminderEmailHtml(String userName, String eventName, LocalDate eventDate,
                                          LocalTime eventTime, String dashboardUrl, String optOutUrl) {
        String name = (userName != null && !userName.isBlank()) ? userName : "Usuário";
        String formattedDate = eventDate != null ? eventDate.format(DATE_FORMATTER) : "";
        String timeSuffix = eventTime != null ? " às " + eventTime.format(TIME_FORMATTER) : "";
        return """
                <!DOCTYPE html>
                <html lang="pt-BR">
                <head>
                    <meta charset="UTF-8">
                    <title>Lembrete de evento</title>
                </head>
                <body style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; background-color: #f8fafc; margin: 0; padding: 24px; color: #1e293b;">
                    <div style="max-width: 560px; margin: 0 auto; background-color: #ffffff; border-radius: 12px; padding: 32px; border: 1px solid #e2e8f0;">
                        <p style="color: #166534; font-weight: 700; font-size: 12px; text-transform: uppercase; letter-spacing: 0.08em; margin: 0 0 8px;">Lembrete toEvent</p>
                        <h2 style="margin-top: 0; color: #0f172a;">Olá, %s!</h2>
                        <p style="font-size: 15px; line-height: 1.6; color: #475569;">
                            O evento <strong>%s</strong> está marcado para <strong>%s%s</strong>.
                        </p>
                        <div style="text-align: center; margin: 28px 0;">
                            <a href="%s" style="background-color: #bdeacb; color: #264832; text-decoration: none; padding: 12px 28px; border-radius: 8px; font-weight: 600; font-size: 15px; display: inline-block;">
                                Ver meus eventos
                            </a>
                        </div>
                        <hr style="border: none; border-top: 1px solid #e2e8f0; margin: 24px 0;">
                        <p style="font-size: 12px; color: #94a3b8; text-align: center; margin: 0;">
                            Você está recebendo este lembrete porque ativou as notificações no toEvent. Não quer mais receber? <a href="%s" style="color: #64748b;">Desativar notificações</a>.
                        </p>
                    </div>
                </body>
                </html>
                """.formatted(
                HtmlUtils.htmlEscape(name),
                HtmlUtils.htmlEscape(eventName),
                HtmlUtils.htmlEscape(formattedDate),
                HtmlUtils.htmlEscape(timeSuffix),
                dashboardUrl,
                optOutUrl
        );
    }
}
