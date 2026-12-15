package com.campusflow.fees;

import com.campusflow.common.CampusFlowProperties;
import com.campusflow.common.crypto.Hashing;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

/**
 * Gateway selection. "sandbox" is a local provider that never moves money:
 * orders are created locally and completion arrives only as an HMAC-signed
 * sandbox webhook that passes through the same verification code path as
 * Razorpay. "razorpay" calls the Razorpay Orders API (test or live keys from
 * environment variables) and verifies Razorpay webhooks / checkout signatures.
 */
@Configuration
public class PaymentGateways {

    @Bean
    PaymentGateway paymentGateway(CampusFlowProperties props, ObjectMapper mapper) {
        var p = props.payments();
        if ("razorpay".equalsIgnoreCase(p.provider())) {
            if (isBlank(p.razorpayKeyId()) || isBlank(p.razorpayKeySecret()) || isBlank(p.razorpayWebhookSecret())) {
                throw new IllegalStateException("Razorpay selected but RAZORPAY_KEY_ID / RAZORPAY_KEY_SECRET / RAZORPAY_WEBHOOK_SECRET are not set");
            }
            return new Razorpay(p.razorpayKeyId(), p.razorpayKeySecret(), p.razorpayWebhookSecret(), mapper);
        }
        return new Sandbox(p.sandboxWebhookSecret());
    }

    private static boolean isBlank(String s) { return s == null || s.isBlank(); }

    public static final class Sandbox implements PaymentGateway {
        private final String webhookSecret;
        public Sandbox(String webhookSecret) { this.webhookSecret = webhookSecret; }
        public String provider() { return "SANDBOX"; }
        public String createOrder(String ref, BigDecimal amount, String currency) { return "sbx_order_" + UUID.randomUUID().toString().replace("-", "").substring(0, 18); }
        public boolean verifyWebhook(String body, String signature) { return Hashing.constantTimeEquals(Hashing.hmacSha256Hex(webhookSecret, body), signature); }
        public boolean verifyCheckout(String o, String pId, String sig) { return Hashing.constantTimeEquals(Hashing.hmacSha256Hex(webhookSecret, o + "|" + pId), sig); }
        public String publicKey() { return "sandbox"; }
        public String sign(String body) { return Hashing.hmacSha256Hex(webhookSecret, body); }
    }

    public static final class Razorpay implements PaymentGateway {
        private final String keyId, keySecret, webhookSecret;
        private final ObjectMapper mapper;
        private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

        Razorpay(String keyId, String keySecret, String webhookSecret, ObjectMapper mapper) {
            this.keyId = keyId;
            this.keySecret = keySecret;
            this.webhookSecret = webhookSecret;
            this.mapper = mapper;
        }

        public String provider() { return "RAZORPAY"; }

        public String createOrder(String ref, BigDecimal amount, String currency) {
            try {
                long paise = amount.multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).longValueExact();
                String body = mapper.writeValueAsString(Map.of("amount", paise, "currency", currency, "receipt", ref));
                String auth = Base64.getEncoder().encodeToString((keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8));
                HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.razorpay.com/v1/orders"))
                        .timeout(Duration.ofSeconds(20)).header("Authorization", "Basic " + auth).header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build();
                HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() / 100 != 2) throw new IllegalStateException("Razorpay order creation failed: HTTP " + res.statusCode());
                return mapper.readTree(res.body()).get("id").asString();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted", e);
            } catch (java.io.IOException e) {
                throw new IllegalStateException("Razorpay unreachable", e);
            }
        }

        public boolean verifyWebhook(String body, String signature) { return Hashing.constantTimeEquals(Hashing.hmacSha256Hex(webhookSecret, body), signature); }
        public boolean verifyCheckout(String o, String p, String sig) { return Hashing.constantTimeEquals(Hashing.hmacSha256Hex(keySecret, o + "|" + p), sig); }
        public String publicKey() { return keyId; }
    }
}
