package com.sangyunpark99.pgapi.payment.service;

import com.sangyunpark99.pgapi.payment.controller.dto.PaymentApproveRequest;
import com.sangyunpark99.pgapi.payment.controller.dto.PaymentResponse;
import com.sangyunpark99.pgapi.payment.domain.Payment;
import com.sangyunpark99.pgapi.payment.repository.PaymentJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentJpaRepository paymentJpaRepository;

    public PaymentResponse approve(PaymentApproveRequest request) {
        Payment payment = paymentJpaRepository.findByPaymentKey(request.paymentKey())
                .orElseGet(() -> saveOrFind(request));

        payment.validateSameRequest(request.orderId(), request.amount());
        return PaymentResponse.from(payment);
    }

    private Payment saveOrFind(PaymentApproveRequest request) {
        try {
            return paymentJpaRepository.saveAndFlush(Payment.approve(
                    request.paymentKey(), request.orderId(), request.amount()));
        } catch (DataIntegrityViolationException e) {
            return paymentJpaRepository.findByPaymentKey(request.paymentKey())
                    .orElseThrow(() -> e);
        }
    }
}
