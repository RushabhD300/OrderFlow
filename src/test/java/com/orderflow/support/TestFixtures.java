package com.orderflow.support;

import java.math.BigDecimal;

import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.orderflow.model.Cart;
import com.orderflow.model.Product;
import com.orderflow.model.ProductType;
import com.orderflow.model.Role;
import com.orderflow.model.User;
import com.orderflow.payment.CardDetails;
import com.orderflow.repository.CartRepository;
import com.orderflow.repository.ProductRepository;
import com.orderflow.repository.UserRepository;
import com.orderflow.security.AppUserDetails;

/** Builds test data through the real repositories. Registered with @Import. */
public class TestFixtures {

    public static final String PASSWORD = "password123";
    public static final CardDetails GOOD_CARD = new CardDetails("4242424242424242", 12, 2099, "123");
    public static final CardDetails DECLINED_CARD = new CardDetails("4000000000000002", 12, 2099, "123");

    private final JdbcTemplate jdbc;
    private final UserRepository userRepository;
    private final CartRepository cartRepository;
    private final ProductRepository productRepository;
    private final PasswordEncoder passwordEncoder;
    private final CacheManager cacheManager;

    public TestFixtures(JdbcTemplate jdbc, UserRepository userRepository, CartRepository cartRepository,
            ProductRepository productRepository, PasswordEncoder passwordEncoder, CacheManager cacheManager) {
        this.jdbc = jdbc;
        this.userRepository = userRepository;
        this.cartRepository = cartRepository;
        this.productRepository = productRepository;
        this.passwordEncoder = passwordEncoder;
        this.cacheManager = cacheManager;
    }

    public void reset() {
        for (String table : new String[] { "payments", "order_items", "orders", "cart_items", "carts", "products", "users" }) {
            jdbc.update("DELETE FROM " + table);
        }
        // Cached catalog responses would otherwise leak between tests
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
    }

    public User admin() {
        return userRepository.save(new User("admin", "admin@example.com", passwordEncoder.encode(PASSWORD), Role.ADMIN));
    }

    public User customer(String username) {
        User user = userRepository.save(new User(username, username + "@example.com",
                passwordEncoder.encode(PASSWORD), Role.CUSTOMER));
        Cart cart = new Cart();
        cart.setCustomer(user);
        cartRepository.save(cart);
        return user;
    }

    public Product product(User admin, String name, int quantity, String price) {
        Product product = new Product();
        product.setName(name);
        product.setDescription(name + " description");
        product.setType(ProductType.ELECTRONICS);
        product.setQuantity(quantity);
        product.setPrice(new BigDecimal(price));
        product.setBrandName("Acme");
        product.setAdmin(admin);
        return productRepository.save(product);
    }

    public int stockOf(Product product) {
        return productRepository.findById(product.getId()).orElseThrow().getQuantity();
    }

    public int cartLines(User customer) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM cart_items ci JOIN carts c ON ci.cart_id = c.id "
                + "WHERE c.customer_id = ?", Integer.class, customer.getId());
    }

    public Long firstCartItemId(User customer) {
        return jdbc.queryForObject("SELECT MIN(ci.id) FROM cart_items ci JOIN carts c ON ci.cart_id = c.id "
                + "WHERE c.customer_id = ?", Long.class, customer.getId());
    }

    public static AppUserDetails principal(User user) {
        return new AppUserDetails(user);
    }
}
