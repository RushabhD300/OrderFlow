package com.orderflow.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.orderflow.model.Product;
import com.orderflow.model.User;
import com.orderflow.support.TestFixtures;
import com.orderflow.support.TestProfiles;

/**
 * Speaks HTTP to the real server exactly as frontend/src/api/client.ts does: read the XSRF-TOKEN
 * cookie, echo it in X-XSRF-TOKEN, log in with Accept: application/json, then call the API with
 * the session cookie. If the security setup changes in a way that breaks the React app, this fails.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles(resolver = TestProfiles.class)
@Import(TestFixtures.class)
class ReactClientContractTest {

    @LocalServerPort
    int port;
    @Autowired
    TestFixtures fixtures;

    private final CookieManager cookies = new CookieManager();
    private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();
    private Product laptop;

    @BeforeEach
    void setUp() {
        fixtures.reset();
        User admin = fixtures.admin();
        fixtures.customer("alice");
        laptop = fixtures.product(admin, "Laptop", 5, "10.00");
    }

    @Test
    void loginAndAddToCartTheWayTheReactClientDoes() throws Exception {
        // Anonymous: the API answers 401 (not a login redirect) and hands out a CSRF cookie
        assertThat(send(get("/api/v1/me")).statusCode()).isEqualTo(401);
        assertThat(csrfToken()).isNotBlank();

        // A write whose header does not match the cookie is rejected
        HttpResponse<String> wrongToken = send(json("/api/v1/auth/register", "{}").header("X-XSRF-TOKEN", "wrong"));
        assertThat(wrongToken.statusCode()).isEqualTo(403);

        HttpResponse<String> login = send(HttpRequest.newBuilder(uri("/users/login"))
                .header("Accept", "application/json")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("X-XSRF-TOKEN", csrfToken())
                .POST(HttpRequest.BodyPublishers.ofString(
                        "username=alice&password=" + TestFixtures.PASSWORD)));
        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(login.body()).contains("\"role\":\"CUSTOMER\"");

        assertThat(send(get("/api/v1/me")).body()).contains("\"username\":\"alice\"");

        // The token rotates on login; the client re-reads the cookie before every write
        HttpResponse<String> added = send(json("/api/v1/cart/items",
                "{\"productId\":" + laptop.getId() + ",\"quantity\":2}").header("X-XSRF-TOKEN", csrfToken()));
        assertThat(added.statusCode()).isEqualTo(200);
        assertThat(added.body()).contains("\"quantity\":2");
    }

    @Test
    void badCredentialsAreAJson401NotARedirect() throws Exception {
        send(get("/api/v1/products"));
        HttpResponse<String> login = send(HttpRequest.newBuilder(uri("/users/login"))
                .header("Accept", "application/json")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("X-XSRF-TOKEN", csrfToken())
                .POST(HttpRequest.BodyPublishers.ofString("username=alice&password=wrong-password")));

        assertThat(login.statusCode()).isEqualTo(401);
        assertThat(login.body()).contains("Invalid username or password");
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private HttpRequest.Builder get(String path) {
        return HttpRequest.newBuilder(uri(path)).header("Accept", "application/json").GET();
    }

    private HttpRequest.Builder json(String path, String body) {
        return HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String csrfToken() {
        return cookies.getCookieStore().getCookies().stream()
                .filter(c -> c.getName().equals("XSRF-TOKEN"))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElse("");
    }
}
