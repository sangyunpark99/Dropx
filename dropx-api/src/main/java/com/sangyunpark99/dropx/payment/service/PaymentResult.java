package com.sangyunpark99.dropx.payment.service;

public record PaymentResult(
    PaymentResultStatus status,
    String transactionId,
    String failReson
) {
    public static PaymentResult success(String transactionId) {
        return new PaymentResult(PaymentResultStatus.SUCCESS, transactionId, null);
    }

    public static PaymentResult failed(String reason) {
        return new PaymentResult(PaymentResultStatus.FAILED, null, reason);
    }

    public static PaymentResult unknown(String reason) {
        return new PaymentResult(PaymentResultStatus.UNKNOWN, null, reason);
    }
}