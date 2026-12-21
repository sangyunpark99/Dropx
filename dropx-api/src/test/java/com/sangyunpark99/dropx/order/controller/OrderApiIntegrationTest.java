package com.sangyunpark99.dropx.order.controller;

import com.sangyunpark99.dropx.order.domain.Order;
import com.sangyunpark99.dropx.order.domain.OrderItem;
import com.sangyunpark99.dropx.order.repository.OrderJpaRepository;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class OrderApiIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserJpaRepository userJpaRepository;

    @Autowired
    private ProductJpaRepository productJpaRepository;

    @Autowired
    private OrderJpaRepository orderJpaRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private MockMvc mockMvc;

    private User user;
    private Product hoodie;
    private Product cap;

    @BeforeEach
    void setUp() {
        ConcurrentTaskRunner.assertNoRunningTasks();
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();

        user = userJpaRepository.save(new User("사람"));
        hoodie = productJpaRepository.save(new Product("후드티", "설명", 10, 50_000));
        cap = productJpaRepository.save(new Product("모자", "설명", 5, 20_000));
    }

    @AfterEach
    void tearDown() {
        ConcurrentTaskRunner.assertNoRunningTasks();
        jdbcTemplate.update("delete from order_item");
        jdbcTemplate.update("delete from orders");
        jdbcTemplate.update("delete from products");
        jdbcTemplate.update("delete from users");
    }

    @Test
    void 주문을_생성하면_200과_주문_id를_응답하고_DB에_저장된다() throws Exception {
        String body = """
                {"userId": %d, "items": [{"productId": %d, "quantity": 2}, {"productId": %d, "quantity": 1}]}
                """.formatted(user.getId(), hoodie.getId(), cap.getId());

        String response = createOrder(body)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long orderId = Long.parseLong(response);

        transactionTemplate.executeWithoutResult(tx -> {
            Order order = orderJpaRepository.findById(orderId).orElseThrow();
            assertThat(order.getUser().getId()).isEqualTo(user.getId());
            assertThat(order.getOrderItems())
                    .extracting(item -> item.getProduct().getId(), OrderItem::getQuantity, OrderItem::getPrice)
                    .containsExactlyInAnyOrder(
                            tuple(hoodie.getId(), 2L, 50_000L),
                            tuple(cap.getId(), 1L, 20_000L)
                    );
        });

        Product foundHoodie = productJpaRepository.findById(hoodie.getId()).orElseThrow();
        assertThat(foundHoodie.getReservedStock()).isEqualTo(2);
        assertThat(foundHoodie.getAvailableStock()).isEqualTo(8);
    }

    @Test
    void 존재하지_않는_사용자면_404와_USER_NOT_FOUND를_응답한다() throws Exception {
        String body = """
                {"userId": 999999, "items": [{"productId": %d, "quantity": 1}]}
                """.formatted(hoodie.getId());

        createOrder(body)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("U001"))
                .andExpect(jsonPath("$.message").value("존재하지 않는 사용자입니다."));

        assertThat(orderJpaRepository.count()).isZero();
    }

    @Test
    void 존재하지_않는_상품이면_404와_PRODUCT_NOT_FOUND를_응답한다() throws Exception {
        String body = """
                {"userId": %d, "items": [{"productId": 999999, "quantity": 1}]}
                """.formatted(user.getId());

        createOrder(body)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("P001"))
                .andExpect(jsonPath("$.message").value("존재하지 않는 상품입니다."));

        assertThat(orderJpaRepository.count()).isZero();
    }

    @Test
    void 재고가_부족하면_409와_OUT_OF_STOCK을_응답한다() throws Exception {
        String body = """
                {"userId": %d, "items": [{"productId": %d, "quantity": 6}]}
                """.formatted(user.getId(), cap.getId());

        createOrder(body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("P002"))
                .andExpect(jsonPath("$.message").value("상품 재고가 부족합니다."));
    }

    @Test
    void 뒤_상품의_재고가_부족하면_앞_상품의_예약도_롤백되고_주문이_저장되지_않는다() throws Exception {
        String body = """
                {"userId": %d, "items": [{"productId": %d, "quantity": 3}, {"productId": %d, "quantity": 6}]}
                """.formatted(user.getId(), hoodie.getId(), cap.getId());

        createOrder(body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("P002"));

        Product foundHoodie = productJpaRepository.findById(hoodie.getId()).orElseThrow();
        assertThat(foundHoodie.getReservedStock()).isZero();
        assertThat(foundHoodie.getAvailableStock()).isEqualTo(10);

        Product foundCap = productJpaRepository.findById(cap.getId()).orElseThrow();
        assertThat(foundCap.getReservedStock()).isZero();
        assertThat(foundCap.getAvailableStock()).isEqualTo(5);

        assertThat(orderJpaRepository.count()).isZero();
    }

    @Test
    void 주문_항목이_비어있으면_400과_INVALID_INPUT을_응답한다() throws Exception {
        String body = """
                {"userId": %d, "items": []}
                """.formatted(user.getId());

        createOrder(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("G001"));
    }

    @Test
    void 사용자_id가_없으면_400과_INVALID_INPUT을_응답한다() throws Exception {
        String body = """
                {"items": [{"productId": %d, "quantity": 1}]}
                """.formatted(hoodie.getId());

        createOrder(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("G001"));
    }

    @Test
    void 상품_id가_없으면_400과_INVALID_INPUT을_응답한다() throws Exception {
        String body = """
                {"userId": %d, "items": [{"quantity": 1}]}
                """.formatted(user.getId());

        createOrder(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("G001"));
    }

    @Test
    void 수량이_0이면_400과_INVALID_INPUT을_응답한다() throws Exception {
        String body = """
                {"userId": %d, "items": [{"productId": %d, "quantity": 0}]}
                """.formatted(user.getId(), hoodie.getId());

        createOrder(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("G001"));
    }

    @Test
    void JSON_형식이_잘못되면_400과_INVALID_INPUT을_응답한다() throws Exception {
        createOrder("{\"userId\": ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("G001"));
    }

    @Test
    void 지원하지_않는_HTTP_메서드면_405와_Allow_헤더를_응답한다() throws Exception {
        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("POST")))
                .andExpect(jsonPath("$.code").value("G003"));
    }

    @Test
    void 지원하지_않는_Content_Type이면_415를_응답한다() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("주문"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("G004"));
    }

    @Test
    void 없는_경로면_404를_응답한다() throws Exception {
        mockMvc.perform(get("/api/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("G005"));
    }

    private ResultActions createOrder(String body) throws Exception {
        return mockMvc.perform(post("/api/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
