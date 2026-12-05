package io.vantiq.auth;

public interface PasswordResetDelivery {
    boolean isConfigured();
    void send(String email, String resetUrl);
}
