package com.sangyunpark99.pgapi.payment.controller;

import com.sangyunpark99.pgapi.payment.controller.dto.PaymentApproveRequest;
import com.sangyunpark99.pgapi.payment.controller.dto.PaymentResponse;
import com.sangyunpark99.pgapi.payment.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping
    public ResponseEntity<PaymentResponse> approve(@Valid @RequestBody PaymentApproveRequest request) {
        return ResponseEntity.ok(paymentService.approve(request));
    }
}
