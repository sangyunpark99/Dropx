package com.sangyunpark99.dropx.payment;

import com.sangyunpark99.dropx.order.controller.dto.OrderCreateRequest.Item;
import com.sangyunpark99.dropx.order.domain.OrderStatus;
import com.sangyunpark99.dropx.order.repository.OrderJpaRepository;
import com.sangyunpark99.dropx.order.service.OrderService;
import com.sangyunpark99.dropx.product.domain.Product;
import com.sangyunpark99.dropx.product.repository.ProductJpaRepository;
import com.sangyunpark99.dropx.support.ConcurrentTaskRunner;
import com.sangyunpark99.dropx.user.domain.User;
import com.sangyunpark99.dropx.user.repository.UserJpaRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class PaymentPgIntegrationTest {

    private static final HttpServer PG_SERVER = startPgServer();
    private static final List<String> PG_REQUESTS = new CopyOnWriteArrayList<>();
    private static volatile HttpHandler pgHandler;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private OrderService orderService;

    @Autowired
    private UserJpaRepository userJpaRepository;

    @Autowired
    private ProductJpaRepository productJpaRepository;

    @Autowired
    private OrderJpaRepository orderJpaRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    private User user;
    private Product hoodie;
    private long orderId;
    private String paymentKey;

    @DynamicPropertySource
    static void pgProperties(DynamicPropertyRegistry registry) {
        registry.add("pg.base-url", () -> "http://localhost:" + PG_SERVER.getAddress().getPort());
    }

    @BeforeEach
    void setUp() {
        ConcurrentTaskRunner.assertNoRunningTasks();
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        PG_REQUESTS.clear();

        user = userJpaRepository.save(new User("사람"));
        hoodie = productJpaRepository.save(new Product("후드티", "설명", 10, 50_000));
        orderId = orderService.createOrder(user.getId(), List.of(new Item(hoodie.getId(), 3)));
        paymentKey = orderJpaRepository.findById(orderId).orElseThrow().getPaymentKey();
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from order_item");
        jdbcTemplate.update("delete from orders");
        jdbcTemplate.update("delete from products");
        jdbcTemplate.update("delete from users");
    }

    @AfterAll
    static void stopPgServer() {
        PG_SERVER.stop(0);
    }

    @Test
    void 주문의_결제_정보가_PG로_한번만_전송된다() throws Exception {
        pgResponds("APPROVED", null);

        pay().andExpect(status().isOk());

        assertThat(PG_REQUESTS).hasSize(1);
        assertThat(PG_REQUESTS.getFirst())
                .contains("\"paymentKey\":\"" + paymentKey + "\"")
                .contains("\"orderId\":\"" + orderId + "\"")
                .contains("\"amount\":150000");
    }

    @Test
    void PG가_승인하면_주문은_PAID가_되고_재고가_확정된다() throws Exception {
        pgResponds("APPROVED", null);

        pay()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.transactionId").value(paymentKey));

        assertOrderAndStock(OrderStatus.PAID, 7, 0);
    }

    @Test
    void PG가_거절하면_주문은_PAYMENT_FAILED가_되고_예약이_해제된다() throws Exception {
        pgResponds("FAILED", "DECLINED");

        pay()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        assertOrderAndStock(OrderStatus.PAYMENT_FAILED, 10, 0);
    }

    @Test
    void PG_응답이_타임아웃되면_주문은_PAYMENT_PENDING으로_남고_예약도_유지된다() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        pgHandler = exchange -> {
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };

        try {
            pay()
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UNKNOWN"));
        } finally {
            release.countDown();
        }

        assertThat(PG_REQUESTS).hasSize(1);
        assertOrderAndStock(OrderStatus.PAYMENT_PENDING, 10, 3);
    }

    @Test
    void PG가_500을_응답하면_주문은_PAYMENT_PENDING으로_남고_예약도_유지된다() throws Exception {
        pgHandler = exchange -> send(exchange, 500, "{\"code\":\"G002\"}");

        pay()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNKNOWN"));

        assertOrderAndStock(OrderStatus.PAYMENT_PENDING, 10, 3);
    }

    private ResultActions pay() throws Exception {
        return mockMvc.perform(post("/api/orders/{orderId}/payments", orderId)
                .header("X-User-Id", user.getId()));
    }

    private void assertOrderAndStock(OrderStatus orderStatus, int stock, int reservedStock) {
        assertThat(orderJpaRepository.findById(orderId).orElseThrow().getOrderStatus()).isEqualTo(orderStatus);

        Product product = productJpaRepository.findById(hoodie.getId()).orElseThrow();
        assertThat(product.getStock()).isEqualTo(stock);
        assertThat(product.getReservedStock()).isEqualTo(reservedStock);
    }

    private void pgResponds(String paymentStatus, String failureReason) {
        String reason = failureReason == null ? "null" : "\"" + failureReason + "\"";
        String body = """
                {"paymentKey":"%s","orderId":"%d","amount":150000,"status":"%s","failureReason":%s}
                """.formatted(paymentKey, orderId, paymentStatus, reason);
        pgHandler = exchange -> send(exchange, 200, body);
    }

    private static void send(HttpExchange exchange, int httpStatus, String body) throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(httpStatus, response.length);
        exchange.getResponseBody().write(response);
    }

    private static HttpServer startPgServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/api/v1/payments", exchange -> {
                try (exchange) {
                    PG_REQUESTS.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    pgHandler.handle(exchange);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException("테스트용 PG 서버를 시작하지 못했습니다.", e);
        }
    }
}
