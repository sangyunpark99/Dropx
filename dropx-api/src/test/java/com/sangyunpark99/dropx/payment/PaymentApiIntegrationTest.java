package com.sangyunpark99.dropx.payment;

import com.sangyunpark99.dropx.order.controller.dto.OrderCreateRequest.Item;
import com.sangyunpark99.dropx.order.domain.Order;
import com.sangyunpark99.dropx.order.domain.OrderStatus;
import com.sangyunpark99.dropx.order.repository.OrderJpaRepository;
import com.sangyunpark99.dropx.order.service.OrderService;
import com.sangyunpark99.dropx.payment.external.FakePaymentClient;
import com.sangyunpark99.dropx.payment.service.PaymentResultStatus;
import com.sangyunpark99.dropx.product.domain.Product;
import com.sangyunpark99.dropx.product.repository.ProductJpaRepository;
import com.sangyunpark99.dropx.user.domain.User;
import com.sangyunpark99.dropx.user.repository.UserJpaRepository;
import com.sangyunpark99.dropx.support.ConcurrentTaskRunner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Import(FakePaymentClient.class)
class PaymentApiIntegrationTest {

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

    @MockitoSpyBean
    private FakePaymentClient fakePaymentClient;

    private MockMvc mockMvc;

    private User user;
    private Product hoodie;
    private long orderId;

    @BeforeEach
    void setUp() {
        ConcurrentTaskRunner.assertNoRunningTasks();
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        fakePaymentClient.willReturn(PaymentResultStatus.SUCCESS);

        user = userJpaRepository.save(new User("사람"));
        hoodie = productJpaRepository.save(new Product("후드티", "설명", 10, 50_000));
        orderId = orderService.createOrder(user.getId(), List.of(new Item(hoodie.getId(), 3)));
    }

    @AfterEach
    void tearDown() {
        ConcurrentTaskRunner.assertNoRunningTasks();
        fakePaymentClient.willReturn(PaymentResultStatus.SUCCESS);
        jdbcTemplate.update("delete from order_item");
        jdbcTemplate.update("delete from orders");
        jdbcTemplate.update("delete from products");
        jdbcTemplate.update("delete from users");
    }

    @Test
    void 결제에_성공하면_주문은_PAID가_되고_재고가_확정된다() throws Exception {
        pay(orderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.transactionId").value("fake-tx-" + orderId));

        assertThat(findOrder(orderId).getOrderStatus()).isEqualTo(OrderStatus.PAID);

        Product product = findProduct(hoodie.getId());
        assertThat(product.getStock()).isEqualTo(7);
        assertThat(product.getReservedStock()).isZero();
        assertThat(product.getAvailableStock()).isEqualTo(7);
    }

    @Test
    void 결제에_실패하면_주문은_PAYMENT_FAILED가_되고_예약이_해제된다() throws Exception {
        fakePaymentClient.willReturn(PaymentResultStatus.FAILED);

        pay(orderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        assertThat(findOrder(orderId).getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);

        Product product = findProduct(hoodie.getId());
        assertThat(product.getStock()).isEqualTo(10);
        assertThat(product.getReservedStock()).isZero();
        assertThat(product.getAvailableStock()).isEqualTo(10);
    }

    @Test
    void 결제_결과를_모르면_주문은_PAYMENT_PENDING으로_남고_예약도_유지된다() throws Exception {
        fakePaymentClient.willReturn(PaymentResultStatus.UNKNOWN);

        pay(orderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNKNOWN"));

        assertThat(findOrder(orderId).getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_PENDING);

        Product product = findProduct(hoodie.getId());
        assertThat(product.getStock()).isEqualTo(10);
        assertThat(product.getReservedStock()).isEqualTo(3);
    }

    @Test
    void PG_호출에서_예외가_나면_UNKNOWN으로_응답하고_주문은_PAYMENT_PENDING으로_남는다() throws Exception {
        doThrow(new RuntimeException("PG timeout")).when(fakePaymentClient).pay(any());

        pay(orderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNKNOWN"));

        assertThat(findOrder(orderId).getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_PENDING);
        assertThat(findProduct(hoodie.getId()).getReservedStock()).isEqualTo(3);
    }

    @Test
    void 이미_결제된_주문을_다시_결제하면_409와_INVALID_ORDER_STATUS를_응답한다() throws Exception {
        pay(orderId).andExpect(status().isOk());

        pay(orderId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("O003"));

        Product product = findProduct(hoodie.getId());
        assertThat(product.getStock()).isEqualTo(7);
        assertThat(product.getReservedStock()).isZero();
    }

    @Test
    void 없는_주문을_결제하면_404와_ORDER_NOT_FOUND를_응답한다() throws Exception {
        pay(999_999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("O001"));
    }

    @Test
    void 다른_사용자의_주문을_결제하면_403과_ORDER_ACCESS_DENIED를_응답하고_아무것도_바뀌지_않는다() throws Exception {
        User other = userJpaRepository.save(new User("다른사람"));

        payAs(orderId, other.getId())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("O004"));

        assertThat(findOrder(orderId).getOrderStatus()).isEqualTo(OrderStatus.READY);
        Product product = findProduct(hoodie.getId());
        assertThat(product.getStock()).isEqualTo(10);
        assertThat(product.getReservedStock()).isEqualTo(3);
        verify(fakePaymentClient, never()).pay(any());
    }

    @Test
    void 다른_사용자의_결제_시도가_거절된_뒤에도_주인은_결제할_수_있다() throws Exception {
        User other = userJpaRepository.save(new User("다른사람"));
        payAs(orderId, other.getId()).andExpect(status().isForbidden());

        pay(orderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        assertThat(findOrder(orderId).getOrderStatus()).isEqualTo(OrderStatus.PAID);
    }

    @Test
    void X_User_Id_헤더가_없으면_401과_UNAUTHORIZED를_응답한다() throws Exception {
        mockMvc.perform(post("/api/orders/{orderId}/payments", orderId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("G006"));

        assertThat(findOrder(orderId).getOrderStatus()).isEqualTo(OrderStatus.READY);
        verify(fakePaymentClient, never()).pay(any());
    }

    @Test
    void X_User_Id_헤더가_숫자가_아니면_401과_UNAUTHORIZED를_응답한다() throws Exception {
        mockMvc.perform(post("/api/orders/{orderId}/payments", orderId)
                        .header("X-User-Id", "abc"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("G006"));

        assertThat(findOrder(orderId).getOrderStatus()).isEqualTo(OrderStatus.READY);
        verify(fakePaymentClient, never()).pay(any());
    }

    @Test
    void 여러_상품을_id_역순으로_주문하고_결제에_성공하면_모든_상품의_재고가_확정된다() throws Exception {
        Product cap = productJpaRepository.save(new Product("모자", "설명", 5, 20_000));
        long multiOrderId = orderService.createOrder(user.getId(), List.of(
                new Item(cap.getId(), 2),
                new Item(hoodie.getId(), 1)
        ));

        pay(multiOrderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        assertThat(findOrder(multiOrderId).getOrderStatus()).isEqualTo(OrderStatus.PAID);

        Product foundHoodie = findProduct(hoodie.getId());
        assertThat(foundHoodie.getStock()).isEqualTo(9);
        assertThat(foundHoodie.getReservedStock()).as("setUp 주문의 예약 3개는 그대로").isEqualTo(3);

        Product foundCap = findProduct(cap.getId());
        assertThat(foundCap.getStock()).isEqualTo(3);
        assertThat(foundCap.getReservedStock()).isZero();
    }

    @Test
    void 여러_상품을_id_역순으로_주문하고_결제에_실패하면_모든_상품의_예약이_해제된다() throws Exception {
        Product cap = productJpaRepository.save(new Product("모자", "설명", 5, 20_000));
        long multiOrderId = orderService.createOrder(user.getId(), List.of(
                new Item(cap.getId(), 2),
                new Item(hoodie.getId(), 1)
        ));
        fakePaymentClient.willReturn(PaymentResultStatus.FAILED);

        pay(multiOrderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        assertThat(findOrder(multiOrderId).getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);

        Product foundHoodie = findProduct(hoodie.getId());
        assertThat(foundHoodie.getStock()).isEqualTo(10);
        assertThat(foundHoodie.getReservedStock()).as("setUp 주문의 예약 3개만 남는다").isEqualTo(3);

        Product foundCap = findProduct(cap.getId());
        assertThat(foundCap.getStock()).isEqualTo(5);
        assertThat(foundCap.getReservedStock()).isZero();
    }

    private ResultActions pay(long orderId) throws Exception {
        return payAs(orderId, user.getId());
    }

    private ResultActions payAs(long orderId, long userId) throws Exception {
        return mockMvc.perform(post("/api/orders/{orderId}/payments", orderId)
                .header("X-User-Id", userId));
    }

    private Order findOrder(long orderId) {
        return orderJpaRepository.findById(orderId).orElseThrow();
    }

    private Product findProduct(long productId) {
        return productJpaRepository.findById(productId).orElseThrow();
    }
}
