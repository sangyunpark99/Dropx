package com.sangyunpark99.pgapi.payment.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PaymentApproveRequest(
        @NotBlank @Size(max = 255) String paymentKey,
        @NotBlank @Size(max = 255) String orderId,
        @NotNull @Positive Long amount
) {
}
