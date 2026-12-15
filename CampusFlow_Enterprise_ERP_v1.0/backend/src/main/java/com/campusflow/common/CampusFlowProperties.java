package com.campusflow.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "campusflow")
public record CampusFlowProperties(
        Security security,
        Demo demo,
        Storage storage,
        Payments payments,
        Redis redis,
        Cors cors,
        Mail mail) {

    public record Security(String jwtSecret, Duration accessTokenTtl, Duration refreshTokenTtl,
                           String dataEncryptionKey, int maxFailedLogins, Duration lockoutDuration,
                           String issuer, boolean secureCookies) {}

    public record Demo(boolean enabled, boolean seedOnStartup) {}

    public record Storage(String type, String localDir, String s3Endpoint, String s3Region, String s3Bucket,
                          String s3AccessKey, String s3SecretKey, String urlSigningSecret, long maxUploadBytes) {}

    public record Payments(String provider, Duration orderExpiry, String razorpayKeyId, String razorpayKeySecret,
                           String razorpayWebhookSecret, String sandboxWebhookSecret, String upiVpa, String upiPayeeName) {}

    public record Redis(boolean enabled) {}

    public record Cors(List<String> allowedOrigins) {}

    public record Mail(String from, boolean enabled) {}
}
