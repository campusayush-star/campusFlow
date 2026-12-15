package com.campusflow.fees;

/** Shared QR rendering helper (UPI payment requests, campus check-in codes). */
public final class PaymentServiceQr {
    private PaymentServiceQr() {}
    public static String qr(String payload) { return PaymentService.qr(payload); }
}
