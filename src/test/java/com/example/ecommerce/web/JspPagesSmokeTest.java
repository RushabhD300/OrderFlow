package com.example.ecommerce.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.example.ecommerce.model.Product;
import com.example.ecommerce.model.User;
import com.example.ecommerce.support.TestFixtures;
import com.example.ecommerce.support.TestProfiles;

/**
 * Drives the real embedded Tomcat over HTTP so every JSP is compiled and rendered,
 * including the CSRF token round trip that MockMvc cannot exercise.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles(resolver = TestProfiles.class)
@Import(TestFixtures.class)
class JspPagesSmokeTest {

    @LocalServerPort
    int port;
    @Autowired
    TestFixtures fixtures;

    private Product laptop;

    @BeforeEach
    void setUp() {
        fixtures.reset();
        User admin = fixtures.admin();
        fixtures.customer("alice");
        laptop = fixtures.product(admin, "<script>alert(1)</script>Laptop", 5, "10.00");
    }

    @Test
    void customerJourneyThroughTheJspPages() throws Exception {
        Browser browser = new Browser();
        assertThat(browser.get("/users/login").body()).contains("Login");
        assertThat(browser.login("alice").headers().firstValue("Location").map(JspPagesSmokeTest::path)).hasValue("/customer/dashboard");

        String dashboard = browser.get("/customer/dashboard").body();
        assertThat(dashboard).contains("Welcome, alice!").contains("&lt;script&gt;").doesNotContain("<script>alert");

        assertThat(browser.post("/customer/cart/add", Map.of("productId", laptop.getId().toString(), "quantity", "2"))
                .statusCode()).isEqualTo(302);
        String cart = browser.get("/customer/cart").body();
        assertThat(cart).contains("Total: 20.00").contains("Pay 20.00 and place order");
        String key = extract(cart, "name=\"idempotencyKey\" value=\"([^\"]+)\"");

        Map<String, String> payment = new LinkedHashMap<>();
        payment.put("idempotencyKey", key);
        payment.put("cardNumber", "4242 4242 4242 4242");
        payment.put("expMonth", "12");
        payment.put("expYear", "2099");
        payment.put("cvc", "123");
        assertThat(browser.post("/customer/checkout", payment).headers().firstValue("Location").map(JspPagesSmokeTest::path)).hasValue("/customer/orders");
        // Resubmitting the same form must not create a second order
        browser.post("/customer/checkout", payment);

        String orders = browser.get("/customer/orders").body();
        assertThat(orders).contains("has been placed and paid").contains("PAID").contains("PENDING");
        assertThat(Pattern.compile("class=\"order-id\"").matcher(orders).results().count()).isEqualTo(1);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(3);

        assertThat(browser.post("/users/logout", Map.of()).headers().firstValue("Location").map(JspPagesSmokeTest::path)).hasValue("/users/login?logout");
        assertThat(browser.get("/customer/orders").statusCode()).isEqualTo(302);
    }

    @Test
    void adminPagesRender() throws Exception {
        Browser browser = new Browser();
        browser.login("admin");

        assertThat(browser.get("/admin/dashboard").body()).contains("Products").contains("/edit").contains("&lt;script&gt;");
        assertThat(browser.get("/admin/products/add").body()).contains("Add New Product");
        assertThat(browser.get("/admin/products/" + laptop.getId() + "/edit").body())
                .contains("Edit Product").contains("name=\"version\"");
        assertThat(browser.get("/admin/orders?status=PENDING&customer=%3Cb%3E").body())
                .contains("Order Management").contains("&lt;b&gt;").doesNotContain("value=\"<b>");
        assertThat(browser.get("/main").body()).contains("Welcome, admin!");
    }

    private static String path(String location) {
        URI uri = URI.create(location);
        return uri.getRawPath() + (uri.getRawQuery() != null ? "?" + uri.getRawQuery() : "");
    }

    private static String extract(String html, String regex) {
        Matcher m = Pattern.compile(regex).matcher(html);
        assertThat(m.find()).as("pattern %s", regex).isTrue();
        return m.group(1);
    }

    /** Minimal cookie-keeping client that sends the CSRF token like a browser form would. */
    private class Browser {
        private final CookieManager cookies = new CookieManager();
        private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies)
                .followRedirects(HttpClient.Redirect.NEVER).build();

        HttpResponse<String> get(String path) throws IOException, InterruptedException {
            return client.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> login(String username) throws IOException, InterruptedException {
            get("/users/login");
            return post("/users/login", Map.of("username", username, "password", TestFixtures.PASSWORD));
        }

        HttpResponse<String> post(String path, Map<String, String> form) throws IOException, InterruptedException {
            Map<String, String> fields = new LinkedHashMap<>(form);
            fields.put("_csrf", csrfToken());
            String body = fields.entrySet().stream()
                    .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                    .collect(Collectors.joining("&"));
            return client.send(HttpRequest.newBuilder(uri(path))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        }

        private String csrfToken() {
            return cookies.getCookieStore().getCookies().stream()
                    .filter(c -> c.getName().equals("XSRF-TOKEN")).map(HttpCookie::getValue)
                    .findFirst().orElseThrow(() -> new AssertionError("no XSRF-TOKEN cookie"));
        }

        private URI uri(String path) {
            return URI.create("http://localhost:" + port + path);
        }
    }
}
