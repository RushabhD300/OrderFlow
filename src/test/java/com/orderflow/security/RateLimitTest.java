package com.orderflow.security;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.orderflow.model.User;
import com.orderflow.support.IntegrationTest;
import com.orderflow.support.TestFixtures;

@IntegrationTest
@TestPropertySource(properties = { "app.rate-limit.login-per-minute=3", "app.rate-limit.checkout-per-minute=2" })
class RateLimitTest {

    private static final String CARD =
            "{\"cardNumber\":\"4242424242424242\",\"expMonth\":12,\"expYear\":2099,\"cvc\":\"123\"}";

    @Autowired
    MockMvc mvc;
    @Autowired
    TestFixtures fixtures;

    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        fixtures.reset();
        alice = fixtures.customer("alice");
        bob = fixtures.customer("bob");
    }

    private static RequestPostProcessor from(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    private MockHttpServletRequestBuilder wrongPassword(String ip) {
        return post("/users/login").with(csrf()).with(from(ip)).accept(MediaType.APPLICATION_JSON)
                .param("username", "alice").param("password", "guess");
    }

    @Test
    void passwordGuessingIsThrottledPerClientIp() throws Exception {
        for (int i = 0; i < 3; i++) {
            mvc.perform(wrongPassword("203.0.113.7")).andExpect(status().isUnauthorized());
        }

        mvc.perform(wrongPassword("203.0.113.7"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.detail").value(containsString("Too many requests")));

        // Another client is unaffected
        mvc.perform(wrongPassword("198.51.100.20")).andExpect(status().isUnauthorized());
    }

    @Test
    void checkoutIsThrottledPerUserNotGlobally() throws Exception {
        // Empty carts make each attempt a cheap 400, but every attempt still counts
        for (int i = 0; i < 2; i++) {
            mvc.perform(checkout(alice, "k" + i)).andExpect(status().isBadRequest());
        }
        mvc.perform(checkout(alice, "k3")).andExpect(status().isTooManyRequests());

        // Same IP, different user: still allowed
        mvc.perform(checkout(bob, "k4")).andExpect(status().isBadRequest());
    }

    private MockHttpServletRequestBuilder checkout(User customer, String key) {
        return post("/api/v1/checkout").with(user(TestFixtures.principal(customer))).with(csrf())
                .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(CARD);
    }
}
