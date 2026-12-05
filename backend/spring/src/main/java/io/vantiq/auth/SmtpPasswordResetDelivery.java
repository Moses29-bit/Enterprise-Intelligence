package io.vantiq.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class SmtpPasswordResetDelivery implements PasswordResetDelivery {
    private final JavaMailSender mailSender;
    private final String host;
    private final String from;

    public SmtpPasswordResetDelivery(
            JavaMailSender mailSender,
            @Value("${spring.mail.host:}") String host,
            @Value("${app.password-reset.from:no-reply@vantiq.local}") String from
    ) {
        this.mailSender = mailSender;
        this.host = host;
        this.from = from;
    }

    @Override
    public boolean isConfigured() {
        return host != null && !host.isBlank();
    }

    @Override
    public void send(String email, String resetUrl) {
        if (!isConfigured()) {
            throw new IllegalStateException("Password reset delivery is not configured.");
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject("Reset your VANTIQ password");
        message.setText("Use this link to reset your VANTIQ password:\n\n" + resetUrl
                + "\n\nIf you did not request this, ignore this email.");
        mailSender.send(message);
    }
}
