package com.marcela_paz.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Envía el código de recuperación.
 *
 * Preferencia: API HTTP de Brevo (HTTPS/443, nunca la bloquea un firewall).
 * Alternativa: SMTP si solo hay MAIL_HOST. Sin ninguno, AuthController
 * mantiene el modo demo.
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);
    private static final String BREVO_URL = "https://api.brevo.com/v3/smtp/email";

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String host;
    private final String remitente;
    private final String brevoApiKey;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();

    public MailService(
        ObjectProvider<JavaMailSender> mailSenderProvider,
        @Value("${spring.mail.host:}") String host,
        @Value("${app.mail.remitente:${spring.mail.username:}}") String remitente,
        @Value("${app.brevo.api-key:}") String brevoApiKey
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.host = host;
        this.remitente = remitente;
        this.brevoApiKey = brevoApiKey;
    }

    public boolean configurado() {
        boolean http = !brevoApiKey.isBlank();
        boolean smtp = !host.isBlank() && mailSenderProvider.getIfAvailable() != null;
        return http || smtp;
    }

    /** Se ejecuta en segundo plano: el usuario no espera al envío. */
    @org.springframework.scheduling.annotation.Async
    public void enviarCodigo(String destino, String codigo) {
        if (enviarPorApiHttp(destino, codigo)) return;
        enviarPorSmtp(destino, codigo);
    }

    private boolean enviarPorApiHttp(String destino, String codigo) {
        if (brevoApiKey.isBlank()) return false;
        try {
            String cuerpo = json.writeValueAsString(Map.of(
                "sender", Map.of(
                    "name", "Escuela Marcela Paz",
                    "email", remitente.isBlank() ? "no-reply@marcelapaz.cl" : remitente
                ),
                "to", List.of(Map.of("email", destino)),
                "subject", "Código de recuperación · Escuela Marcela Paz",
                "textContent", texto(codigo)
            ));

            HttpRequest request = HttpRequest.newBuilder(URI.create(BREVO_URL))
                .header("api-key", brevoApiKey)
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo))
                .build();

            HttpResponse<String> respuesta = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (respuesta.statusCode() >= 200 && respuesta.statusCode() < 300) {
                log.info("Código de recuperación enviado (Brevo HTTP) a {}", destino);
                return true;
            }
            log.warn("Brevo HTTP respondió {} al enviar a {}", respuesta.statusCode(), destino);
            return false;
        } catch (Exception ex) {
            log.warn("Error enviando por Brevo HTTP a {}: {}", destino, ex.getMessage());
            return false;
        }
    }

    private void enviarPorSmtp(String destino, String codigo) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null || host.isBlank()) return;
        try {
            SimpleMailMessage mensaje = new SimpleMailMessage();
            mensaje.setFrom(remitente.isBlank() ? "no-reply@marcelapaz.cl" : remitente);
            mensaje.setTo(destino);
            mensaje.setSubject("Código de recuperación · Escuela Marcela Paz");
            mensaje.setText(texto(codigo));
            sender.send(mensaje);
            log.info("Código de recuperación enviado (SMTP) a {}", destino);
        } catch (Exception ex) {
            log.warn("No se pudo enviar el correo a {}: {}", destino, ex.getMessage());
        }
    }

    private String texto(String codigo) {
        return "Tu código de recuperación es: " + codigo + "\n\n" +
            "Vence en 15 minutos. Si no lo solicitaste, ignora este mensaje.";
    }
}
