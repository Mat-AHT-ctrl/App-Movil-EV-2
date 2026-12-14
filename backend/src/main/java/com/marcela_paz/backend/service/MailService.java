package com.marcela_paz.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Envía el código de recuperación por correo si hay SMTP configurado
 * (MAIL_HOST, MAIL_PORT, MAIL_USERNAME, MAIL_PASSWORD). Si no, el
 * AuthController mantiene el modo demo.
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String host;
    private final String remitente;

    public MailService(
        ObjectProvider<JavaMailSender> mailSenderProvider,
        @Value("${spring.mail.host:}") String host,
        @Value("${app.mail.remitente:${spring.mail.username:}}") String remitente
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.host = host;
        this.remitente = remitente;
    }

    public boolean configurado() {
        return !host.isBlank() && mailSenderProvider.getIfAvailable() != null;
    }

    /** Devuelve true si el correo salió correctamente. */
    public boolean enviarCodigo(String destino, String codigo) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null || host.isBlank()) return false;
        try {
            SimpleMailMessage mensaje = new SimpleMailMessage();
            mensaje.setFrom(remitente.isBlank() ? "no-reply@marcelapaz.cl" : remitente);
            mensaje.setTo(destino);
            mensaje.setSubject("Código de recuperación · Escuela Marcela Paz");
            mensaje.setText(
                "Tu código de recuperación es: " + codigo + "\n\n" +
                "Vence en 15 minutos. Si no lo solicitaste, ignora este mensaje."
            );
            sender.send(mensaje);
            return true;
        } catch (Exception ex) {
            log.warn("No se pudo enviar el correo a {}: {}", destino, ex.getMessage());
            return false;
        }
    }
}
