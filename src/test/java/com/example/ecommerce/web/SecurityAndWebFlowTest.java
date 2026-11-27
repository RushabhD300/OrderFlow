package com.example.ecommerce.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.example.ecommerce.model.Product;
import com.example.ecommerce.model.User;
import com.example.ecommerce.repository.ProductRepository;
import com.example.ecommerce.repository.UserRepository;
import com.example.ecommerce.service.CartService;
import com.example.ecommerce.support.IntegrationTest;
import com.example.ecommerce.support.TestFixtures;

@IntegrationTest
class SecurityAndWebFlowTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestFixtures fixtures;
    @Autowired
    UserRepository userRepository;
    @Autowired
    ProductRepository productRepository;
    @Autowired
    CartService cartService;
    @Autowired
    PasswordEncoder passwordEncoder;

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

    @Test
    void anonymousUsersAreSentToLogin() throws Exception {
        mvc.perform(get("/customer/dashboard")).andExpect(redirectedUrlPattern("**/users/login"));
        mvc.perform(get("/admin/orders")).andExpect(redirectedUrlPattern("**/users/login"));
    }

    @Test
    void healthCheckIsPublicButOtherActuatorEndpointsAreNot() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/env")).andExpect(redirectedUrlPattern("**/users/login"));
    }

    @Test
    void customersCannotReachAdminPages() throws Exception {
        mvc.perform(get("/admin/dashboard").with(user(TestFixtures.principal(alice))))
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void adminsCannotUseCustomerCart() throws Exception {
        mvc.perform(get("/customer/cart").with(user(TestFixtures.principal(admin))))
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void loginRedirectsEachRoleToItsDashboard() throws Exception {
        mvc.perform(post("/users/login").with(csrf()).param("username", "alice").param("password", TestFixtures.PASSWORD))
                .andExpect(redirectedUrl("/customer/dashboard"));
        mvc.perform(post("/users/login").with(csrf()).param("username", "admin").param("password", TestFixtures.PASSWORD))
                .andExpect(redirectedUrl("/admin/dashboard"));
        mvc.perform(post("/users/login").with(csrf()).param("username", "alice").param("password", "wrong"))
                .andExpect(redirectedUrl("/users/login?error"));
    }

    @Test
    void loginWithoutCsrfTokenIsRejected() throws Exception {
        mvc.perform(post("/users/login").param("username", "alice").param("password", TestFixtures.PASSWORD))
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void stateChangingPostWithoutCsrfTokenIsRejected() throws Exception {
        mvc.perform(post("/customer/cart/add").with(user(TestFixtures.principal(alice)))
                .param("productId", laptop.getId().toString()).param("quantity", "1"))
                .andExpect(redirectedUrl("/"));
        assertThat(fixtures.cartLines(alice)).isZero();
    }

    @Test
    void registrationStoresABcryptHashNeverThePassword() throws Exception {
        mvc.perform(post("/users/register").with(csrf())
                .param("username", "newbie").param("email", "Newbie@Example.com")
                .param("password", "s3cret-pass").param("confirmPassword", "s3cret-pass"))
                .andExpect(redirectedUrl("/users/login?registered"));

        User created = userRepository.findByUserName("newbie").orElseThrow();
        assertThat(created.getEmail()).isEqualTo("newbie@example.com");
        assertThat(created.getPassword()).startsWith("$2").doesNotContain("s3cret-pass");
        assertThat(passwordEncoder.matches("s3cret-pass", created.getPassword())).isTrue();
        assertThat(cartService.getCart(created.getId())).isNotNull();
    }

    @Test
    void registrationRejectsDuplicateUsernameAndShortPassword() throws Exception {
        mvc.perform(post("/users/register").with(csrf())
                .param("username", "alice").param("email", "other@example.com")
                .param("password", "s3cret-pass").param("confirmPassword", "s3cret-pass"))
                .andExpect(status().isOk());
        mvc.perform(post("/users/register").with(csrf())
                .param("username", "shorty").param("email", "shorty@example.com")
                .param("password", "short").param("confirmPassword", "short"))
                .andExpect(status().isOk());
        assertThat(userRepository.findByUserName("shorty")).isEmpty();
    }

    @Test
    void productDeleteNoLongerWorksOverGet() throws Exception {
        mvc.perform(get("/admin/products/" + laptop.getId() + "/delete").with(user(TestFixtures.principal(admin))))
                .andExpect(status().isMethodNotAllowed());
        assertThat(productRepository.findById(laptop.getId()).orElseThrow().isActive()).isTrue();
    }

    @Test
    void productDeleteIsASoftDeleteThatAlsoClearsOpenCarts() throws Exception {
        cartService.addItem(alice.getId(), laptop.getId(), 1);

        mvc.perform(post("/admin/products/" + laptop.getId() + "/delete").with(csrf())
                .with(user(TestFixtures.principal(admin))))
                .andExpect(redirectedUrl("/admin/dashboard"));

        assertThat(productRepository.findById(laptop.getId()).orElseThrow().isActive()).isFalse();
        assertThat(fixtures.cartLines(alice)).isZero();
    }

    @Test
    void staleProductEditIsRejected() throws Exception {
        mvc.perform(post("/admin/products/" + laptop.getId() + "/edit").with(csrf())
                .with(user(TestFixtures.principal(admin)))
                .header("Referer", "http://localhost/admin/products/" + laptop.getId() + "/edit")
                .param("name", "Renamed").param("description", "d").param("type", "BOOK")
                .param("quantity", "3").param("price", "5.00").param("brandName", "b")
                .param("version", "99"))
                .andExpect(redirectedUrl("/admin/products/" + laptop.getId() + "/edit"))
                .andExpect(flash().attributeExists("error"));
        assertThat(productRepository.findById(laptop.getId()).orElseThrow().getName()).isEqualTo("Laptop");
    }

    @Test
    void customerCanOnlyRemoveItemsFromTheirOwnCart() throws Exception {
        User bob = fixtures.customer("bob");
        Long aliceItem = cartService.addItem(alice.getId(), laptop.getId(), 1).getItems().get(0).getId();

        mvc.perform(post("/customer/cart/remove/" + aliceItem).with(csrf()).with(user(TestFixtures.principal(bob))))
                .andExpect(flash().attribute("error", "Cart item not found"));
        assertThat(fixtures.cartLines(alice)).isEqualTo(1);
    }

    @Test
    void checkoutFormDoubleSubmitPlacesOneOrder() throws Exception {
        cartService.addItem(alice.getId(), laptop.getId(), 1);
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/customer/checkout").with(csrf()).with(user(TestFixtures.principal(alice)))
                    .param("idempotencyKey", "form-key-1").param("cardNumber", "4242 4242 4242 4242")
                    .param("expMonth", "12").param("expYear", "2099").param("cvc", "123"))
                    .andExpect(redirectedUrl("/customer/orders"));
        }
        assertThat(fixtures.stockOf(laptop)).isEqualTo(4);
    }
}
