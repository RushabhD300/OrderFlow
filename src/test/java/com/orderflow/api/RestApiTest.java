package com.orderflow.api;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.orderflow.model.Product;
import com.orderflow.model.ProductType;
import com.orderflow.model.User;
import com.orderflow.repository.ProductRepository;
import com.orderflow.service.CartService;
import com.orderflow.support.IntegrationTest;
import com.orderflow.support.TestFixtures;

@IntegrationTest
class RestApiTest {

    private static final String GOOD_PAYMENT =
            "{\"cardNumber\":\"4242424242424242\",\"expMonth\":12,\"expYear\":2099,\"cvc\":\"123\"}";
    private static final String DECLINED_PAYMENT =
            "{\"cardNumber\":\"4000000000000002\",\"expMonth\":12,\"expYear\":2099,\"cvc\":\"123\"}";

    @Autowired
    MockMvc mvc;
    @Autowired
    TestFixtures fixtures;
    @Autowired
    CartService cartService;
    @Autowired
    ProductRepository productRepository;

    private User admin;
    private User alice;
    private Product laptop;

    @BeforeEach
    void setUp() {
        fixtures.reset();
        admin = fixtures.admin();
        alice = fixtures.customer("alice");
        laptop = fixtures.product(admin, "Laptop", 5, "10.00");
    }

    private MockHttpServletRequestBuilder asAlice(MockHttpServletRequestBuilder request) {
        return request.with(user(TestFixtures.principal(alice))).with(csrf()).contentType(MediaType.APPLICATION_JSON);
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.with(user(TestFixtures.principal(admin))).with(csrf()).contentType(MediaType.APPLICATION_JSON);
    }

    @Test
    void catalogIsPublicAndPaged() throws Exception {
        mvc.perform(get("/api/v1/products?size=500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].name").value("Laptop"))
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void catalogSearchFiltersByTextAndType() throws Exception {
        Product novel = fixtures.product(admin, "Dune", 3, "9.99");
        novel.setType(ProductType.BOOK);
        novel.setBrandName("Ace Books");
        productRepository.save(novel);
        Product retired = fixtures.product(admin, "Laptop Stand", 3, "5.00");
        retired.setActive(false);
        productRepository.save(retired);

        mvc.perform(get("/api/v1/products?q=LAP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].name").value("Laptop"))
                .andExpect(jsonPath("$.content[0].version").isNumber());
        mvc.perform(get("/api/v1/products?q=ace books")).andExpect(jsonPath("$.content[0].name").value("Dune"));
        mvc.perform(get("/api/v1/products?type=BOOK")).andExpect(jsonPath("$.content", hasSize(1)));
        mvc.perform(get("/api/v1/products?type=BOOK&q=laptop")).andExpect(jsonPath("$.content", hasSize(0)));
        // LIKE wildcards in the search text are matched literally
        mvc.perform(get("/api/v1/products?q=%25")).andExpect(jsonPath("$.content", hasSize(0)));
        mvc.perform(get("/api/v1/products?type=TOASTER")).andExpect(status().isBadRequest());
    }

    @Test
    void catalogResponsesAreCachedAndAdminWritesEvictThem() throws Exception {
        mvc.perform(get("/api/v1/products/" + laptop.getId())).andExpect(jsonPath("$.price").value(10.00));

        // A change that bypasses the service (e.g. stock moved by checkout) is served stale until the TTL...
        laptop = productRepository.findById(laptop.getId()).orElseThrow();
        laptop.setPrice(new BigDecimal("12.00"));
        productRepository.save(laptop);
        mvc.perform(get("/api/v1/products/" + laptop.getId())).andExpect(jsonPath("$.price").value(10.00));

        // ...but an admin edit evicts the cache immediately
        mvc.perform(asAdmin(put("/api/v1/admin/products/" + laptop.getId())).content("""
                {"name":"Laptop","description":"d","type":"ELECTRONICS","quantity":5,"price":15.00,"brandName":"Acme"}
                """)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/products/" + laptop.getId())).andExpect(jsonPath("$.price").value(15.00));
        mvc.perform(get("/api/v1/products")).andExpect(jsonPath("$.content[0].price").value(15.00));
    }

    @Test
    void protectedEndpointsReturnStatusCodesNotRedirects() throws Exception {
        mvc.perform(get("/api/v1/cart")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/orders").with(user(TestFixtures.principal(alice)))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/cart/items").with(user(TestFixtures.principal(alice)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"productId\":1,\"quantity\":1}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void cartLifecycle() throws Exception {
        mvc.perform(asAlice(post("/api/v1/cart/items"))
                .content("{\"productId\":" + laptop.getId() + ",\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(20.00));

        Long itemId = fixtures.firstCartItemId(alice);
        mvc.perform(asAlice(patch("/api/v1/cart/items/" + itemId)).content("{\"quantity\":9}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Not enough stock available for Laptop"));
        mvc.perform(asAlice(delete("/api/v1/cart/items/" + itemId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    void checkoutIsIdempotentOverHttp() throws Exception {
        cartService.addItem(alice.getId(), laptop.getId(), 1);

        mvc.perform(asAlice(post("/api/v1/checkout")).header("Idempotency-Key", "api-key-1").content(GOOD_PAYMENT))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(asAlice(post("/api/v1/checkout")).header("Idempotency-Key", "api-key-1").content(GOOD_PAYMENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));
        mvc.perform(asAlice(get("/api/v1/orders")))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void checkoutRequiresIdempotencyKeyAndValidCard() throws Exception {
        cartService.addItem(alice.getId(), laptop.getId(), 1);

        mvc.perform(asAlice(post("/api/v1/checkout")).content(GOOD_PAYMENT))
                .andExpect(status().isBadRequest());
        mvc.perform(asAlice(post("/api/v1/checkout")).header("Idempotency-Key", "k")
                .content("{\"cardNumber\":\"abc\",\"expMonth\":13,\"expYear\":2099,\"cvc\":\"1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.cardNumber").exists())
                .andExpect(jsonPath("$.errors.expMonth").exists())
                .andExpect(jsonPath("$.errors.cvc").exists());
        // Missing details, or a token mixed with card fields, are both rejected
        mvc.perform(asAlice(post("/api/v1/checkout")).header("Idempotency-Key", "k").content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.paymentDetailsComplete").exists());
        mvc.perform(asAlice(post("/api/v1/checkout")).header("Idempotency-Key", "k")
                .content("{\"paymentMethodId\":\"pm_card_visa\",\"cvc\":\"123\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void checkoutAcceptsAProviderPaymentMethodInsteadOfACard() throws Exception {
        cartService.addItem(alice.getId(), laptop.getId(), 1);

        mvc.perform(asAlice(post("/api/v1/checkout")).header("Idempotency-Key", "pm-1")
                .content("{\"paymentMethodId\":\"pm_card_visa\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));

        cartService.addItem(alice.getId(), laptop.getId(), 1);
        mvc.perform(asAlice(post("/api/v1/checkout")).header("Idempotency-Key", "pm-2")
                .content("{\"paymentMethodId\":\"pm_card_chargeDeclined\"}"))
                .andExpect(status().isPaymentRequired());
    }

    @Test
    void declinedCardReturns402WithTheOrderId() throws Exception {
        cartService.addItem(alice.getId(), laptop.getId(), 1);

        mvc.perform(asAlice(post("/api/v1/checkout")).header("Idempotency-Key", "api-key-2").content(DECLINED_PAYMENT))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.detail").value("Payment failed: card_declined"))
                .andExpect(jsonPath("$.orderId").isNumber());
    }

    @Test
    void adminManagesProductsAndOrders() throws Exception {
        mvc.perform(asAdmin(post("/api/v1/admin/products")).content("""
                {"name":"Book","description":"A book","type":"BOOK","quantity":3,"price":12.50,"brandName":"Pub"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber());
        mvc.perform(asAdmin(post("/api/v1/admin/products")).content("{\"name\":\"\",\"price\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.price").exists());

        cartService.addItem(alice.getId(), laptop.getId(), 1);
        mvc.perform(asAlice(post("/api/v1/checkout")).header("Idempotency-Key", "k-3").content(GOOD_PAYMENT));

        mvc.perform(asAdmin(get("/api/v1/admin/orders?paymentStatus=PAID&customer=ali")))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(asAdmin(get("/api/v1/admin/orders?status=NOT_A_STATUS")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidStatusTransitionIsAConflict() throws Exception {
        cartService.addItem(alice.getId(), laptop.getId(), 1);
        String body = mvc.perform(asAlice(post("/api/v1/checkout")).header("Idempotency-Key", "k-4").content(GOOD_PAYMENT))
                .andReturn().getResponse().getContentAsString();
        String id = String.valueOf(JsonPath.<Integer>read(body, "$.id"));

        mvc.perform(asAdmin(patch("/api/v1/admin/orders/" + id + "/status")).content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveryStatus").value("DELIVERED"));
        mvc.perform(asAdmin(patch("/api/v1/admin/orders/" + id + "/status")).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void jsonLoginReturnsTheUserInsteadOfRedirecting() throws Exception {
        mvc.perform(post("/users/login").with(csrf()).accept(MediaType.APPLICATION_JSON)
                .param("username", "alice").param("password", TestFixtures.PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
        mvc.perform(post("/users/login").with(csrf()).accept(MediaType.APPLICATION_JSON)
                .param("username", "alice").param("password", "nope"))
                .andExpect(status().isUnauthorized());
    }
}
