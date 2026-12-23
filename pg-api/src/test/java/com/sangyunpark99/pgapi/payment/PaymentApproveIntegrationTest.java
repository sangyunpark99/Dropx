package com.sangyunpark99.pgapi.payment;

import com.sangyunpark99.pgapi.exception.BusinessException;
import com.sangyunpark99.pgapi.payment.controller.dto.PaymentApproveRequest;
import com.sangyunpark99.pgapi.payment.controller.dto.PaymentResponse;
import com.sangyunpark99.pgapi.payment.domain.Payment;
import com.sangyunpark99.pgapi.payment.domain.PaymentStatus;
import com.sangyunpark99.pgapi.payment.exception.PaymentErrorCode;
import com.sangyunpark99.pgapi.payment.repository.PaymentJpaRepository;
import com.sangyunpark99.pgapi.payment.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class PaymentApproveIntegrationTest {

    private static final int THREAD_COUNT = 10;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentJpaRepository paymentJpaRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        paymentJpaRepository.deleteAll();
    }

    @Test
    void 결제를_승인하면_저장하고_APPROVED를_응답한다() throws Exception {
        approve("""
                {"paymentKey": "order-1", "orderId": "1", "amount": 50000}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentKey").value("order-1"))
                .andExpect(jsonPath("$.orderId").value("1"))
                .andExpect(jsonPath("$.amount").value(50_000))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.failureReason").isEmpty());

        Payment payment = paymentJpaRepository.findByPaymentKey("order-1").orElseThrow();
        assertThat(payment.getOrderId()).isEqualTo("1");
        assertThat(payment.getAmount()).isEqualTo(50_000);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.APPROVED);
    }

    @Test
    void orderId를_숫자로_보내도_문자열로_받는다() throws Exception {
        approve("""
                {"paymentKey": "order-1", "orderId": 1, "amount": 50000}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value("1"));
    }

    @Test
    void 같은_요청을_다시_보내면_같은_결과를_응답하고_결제는_하나만_남는다() {
        PaymentApproveRequest request = new PaymentApproveRequest("order-1", "1", 50_000L);

        PaymentResponse first = paymentService.approve(request);
        PaymentResponse second = paymentService.approve(request);

        assertThat(second).isEqualTo(first);
        assertThat(paymentJpaRepository.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ORDER-1", "order-1 "})
    void 대소문자나_뒤_공백이_다른_paymentKey는_별도의_결제로_저장한다(String otherKey) {
        paymentService.approve(new PaymentApproveRequest("order-1", "1", 50_000L));

        PaymentResponse other = paymentService.approve(new PaymentApproveRequest(otherKey, "1", 50_000L));

        assertThat(other.paymentKey()).isEqualTo(otherKey);
        assertThat(paymentJpaRepository.count()).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"paymentKey": "order-1", "orderId": "1", "amount": 40000}
            """,
            """
            {"paymentKey": "order-1", "orderId": "2", "amount": 50000}
            """
    })
    void 같은_paymentKey로_금액이나_주문이_다르면_409를_응답하고_기존_결제는_그대로다(String body) throws Exception {
        paymentService.approve(new PaymentApproveRequest("order-1", "1", 50_000L));

        approve(body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("P001"));

        assertThat(paymentJpaRepository.count()).isEqualTo(1);
        Payment payment = paymentJpaRepository.findByPaymentKey("order-1").orElseThrow();
        assertThat(payment.getOrderId()).isEqualTo("1");
        assertThat(payment.getAmount()).isEqualTo(50_000);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"paymentKey": " ", "orderId": "1", "amount": 50000}
            """,
            """
            {"paymentKey": "order-1", "amount": 50000}
            """,
            """
            {"paymentKey": "order-1", "orderId": "1"}
            """,
            """
            {"paymentKey": "order-1", "orderId": "1", "amount": 0}
            """,
            "{잘못된 JSON"
    })
    void 요청_값이_올바르지_않으면_400을_응답하고_저장하지_않는다(String body) throws Exception {
        approve(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("G001"));

        assertThat(paymentJpaRepository.count()).isZero();
    }

    @Test
    void 같은_요청이_동시에_들어와도_모두_같은_결과를_받고_결제는_하나만_저장된다() throws Exception {
        List<Object> results = approveConcurrently(i -> new PaymentApproveRequest("order-1", "1", 50_000L));

        assertThat(results).hasSize(THREAD_COUNT)
                .containsOnly(new PaymentResponse("order-1", "1", 50_000, PaymentStatus.APPROVED, null));
        assertThat(paymentJpaRepository.count()).isEqualTo(1);
    }

    @Test
    void 같은_paymentKey로_금액이_다른_요청이_동시에_들어오면_하나만_승인되고_나머지는_충돌한다() throws Exception {
        List<Object> results = approveConcurrently(i -> new PaymentApproveRequest("order-1", "1", 10_000L + i));

        assertThat(results).filteredOn(PaymentResponse.class::isInstance).hasSize(1);
        assertThat(results).filteredOn(result -> result instanceof BusinessException e
                        && e.getErrorCode() == PaymentErrorCode.PAYMENT_KEY_CONFLICT)
                .hasSize(THREAD_COUNT - 1);
        assertThat(paymentJpaRepository.count()).isEqualTo(1);
    }

    private ResultActions approve(String body) throws Exception {
        return mockMvc.perform(post("/api/v1/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private List<Object> approveConcurrently(IntFunction<PaymentApproveRequest> requestFactory) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
        CyclicBarrier barrier = new CyclicBarrier(THREAD_COUNT);
        try {
            List<Future<PaymentResponse>> futures = new ArrayList<>();
            for (int i = 0; i < THREAD_COUNT; i++) {
                PaymentApproveRequest request = requestFactory.apply(i);
                futures.add(executor.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return paymentService.approve(request);
                }));
            }

            List<Object> results = new ArrayList<>();
            for (Future<PaymentResponse> future : futures) {
                try {
                    results.add(future.get(30, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    results.add(e.getCause());
                }
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }
}
