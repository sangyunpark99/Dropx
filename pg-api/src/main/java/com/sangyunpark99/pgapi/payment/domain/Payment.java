package com.sangyunpark99.pgapi.payment.domain;

import com.sangyunpark99.pgapi.exception.BusinessException;
import com.sangyunpark99.pgapi.payment.exception.PaymentErrorCode;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Collate;

import java.time.LocalDateTime;

@Entity
@Table(name = "payments", uniqueConstraints =
@UniqueConstraint(name = "uk_payments_payment_key", columnNames = "payment_key"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Collate("utf8mb4_0900_bin")
    @Column(name = "payment_key", nullable = false, updatable = false)
    private String paymentKey;

    @Column(nullable = false, updatable = false)
    private String orderId;

    @Column(nullable = false, updatable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;

    private String failureReason;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private Payment(String paymentKey, String orderId, long amount, PaymentStatus status) {
        this.paymentKey = paymentKey;
        this.orderId = orderId;
        this.amount = amount;
        this.status = status;
        this.createdAt = LocalDateTime.now();
    }

    public static Payment approve(String paymentKey, String orderId, long amount) {
        return new Payment(paymentKey, orderId, amount, PaymentStatus.APPROVED);
    }

    public void validateSameRequest(String orderId, long amount) {
        if (!this.orderId.equals(orderId) || this.amount != amount) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_KEY_CONFLICT);
        }
    }
}
