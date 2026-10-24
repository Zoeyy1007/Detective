package com.example.detective.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class PasswordResetMailer {
    private final JavaMailSender mailSender;
    private final boolean enabled;
    private final String from;
    private final String publicUrl;

    public PasswordResetMailer(
            JavaMailSender mailSender,
            @Value("${app.auth.email-enabled:false}") boolean enabled,
            @Value("${app.auth.email-from:Detective <no-reply@localhost>}") String from,
            @Value("${app.auth.public-url:http://localhost:3000}") String publicUrl
    ) {
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
        this.publicUrl = publicUrl.replaceAll("/+$", "");
    }

    public void send(String email, String token) {
        if (!enabled) return;
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject("Reset your Detective password");
        message.setText("Use this link to choose a new password. It expires soon and can be used once:\n\n"
                + publicUrl + "/reset-password?token=" + token
                + "\n\nIf you did not request this, you can ignore this email.");
        mailSender.send(message);
    }
}
