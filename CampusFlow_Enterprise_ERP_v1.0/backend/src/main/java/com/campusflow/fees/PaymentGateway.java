package com.campusflow.fees;

import java.math.BigDecimal;

/** Server-side payment provider integration. Card/bank credentials never touch CampusFlow. */
public interface PaymentGateway {
    String provider();

    /** Creates an order at the provider and returns its id. */
    String createOrder(String receiptRef, BigDecimal amount, String currency);

    /** Verifies the webhook body signature with the provider's webhook secret. */
    boolean verifyWebhook(String body, String signature);

    /** Verifies the checkout callback signature (order_id|payment_id). */
    boolean verifyCheckout(String providerOrderId, String providerPaymentId, String signature);

    /** Public key the browser checkout may use (never the secret). */
    String publicKey();
}
