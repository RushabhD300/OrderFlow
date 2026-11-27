package com.example.ecommerce.config;

import java.math.BigDecimal;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.example.ecommerce.model.Cart;
import com.example.ecommerce.model.Product;
import com.example.ecommerce.model.ProductType;
import com.example.ecommerce.model.Role;
import com.example.ecommerce.model.User;
import com.example.ecommerce.repository.CartRepository;
import com.example.ecommerce.repository.ProductRepository;
import com.example.ecommerce.repository.UserRepository;

/**
 * Fills an empty database for the public demo: a "demo" customer and a small catalog.
 * Off unless {@code app.demo.enabled=true}; runs after {@link DatabaseInitializer} so the admin exists.
 */
@Component
@Order(2)
@ConditionalOnProperty(name = "app.demo.enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private static final Object[][] CATALOG = {
            { "Noise-Cancelling Headphones", "Over-ear, 30-hour battery", ProductType.ELECTRONICS, "Sonora", "199.00", 25 },
            { "Mechanical Keyboard", "Hot-swappable switches, USB-C", ProductType.ELECTRONICS, "Keyforge", "89.00", 40 },
            { "4K Monitor 27\"", "IPS panel, 60 Hz, HDR10", ProductType.ELECTRONICS, "Lumina", "329.00", 12 },
            { "Wireless Mouse", "Ergonomic, 6 buttons", ProductType.ELECTRONICS, "Keyforge", "35.00", 60 },
            { "Last One In Stock", "Only one unit: try buying it from two browsers at once", ProductType.ELECTRONICS, "Acme", "49.00", 1 },
            { "Designing Data-Intensive Applications", "Martin Kleppmann", ProductType.BOOK, "O'Reilly", "45.00", 30 },
            { "Clean Code", "Robert C. Martin", ProductType.BOOK, "Prentice Hall", "38.00", 30 },
            { "Spring in Action", "Craig Walls, 6th edition", ProductType.BOOK, "Manning", "49.00", 20 },
    };

    private final UserRepository userRepository;
    private final CartRepository cartRepository;
    private final ProductRepository productRepository;
    private final PasswordEncoder passwordEncoder;
    private final String demoPassword;

    public DemoDataSeeder(UserRepository userRepository, CartRepository cartRepository,
            ProductRepository productRepository, PasswordEncoder passwordEncoder,
            @Value("${app.demo.customer-password:}") String demoPassword) {
        this.userRepository = userRepository;
        this.cartRepository = cartRepository;
        this.productRepository = productRepository;
        this.passwordEncoder = passwordEncoder;
        this.demoPassword = demoPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        createDemoCustomerIfMissing();
        seedCatalogIfEmpty();
    }

    void createDemoCustomerIfMissing() {
        if (userRepository.existsByUserName("demo")) {
            return;
        }
        if (demoPassword.isBlank()) {
            log.warn("Demo mode is on but DEMO_PASSWORD is not set; skipping the demo customer.");
            return;
        }
        User demo = userRepository.save(new User("demo", "demo@example.com", passwordEncoder.encode(demoPassword), Role.CUSTOMER));
        Cart cart = new Cart();
        cart.setCustomer(demo);
        cartRepository.save(cart);
        log.info("Demo customer created");
    }

    void seedCatalogIfEmpty() {
        if (productRepository.count() > 0) {
            return;
        }
        Optional<User> admin = userRepository.findAll().stream().filter(u -> u.getRole() == Role.ADMIN).findFirst();
        if (admin.isEmpty()) {
            log.warn("Demo mode is on but no admin exists yet; skipping the demo catalog.");
            return;
        }
        for (Object[] row : CATALOG) {
            Product product = new Product();
            product.setName((String) row[0]);
            product.setDescription((String) row[1]);
            product.setType((ProductType) row[2]);
            product.setBrandName((String) row[3]);
            product.setPrice(new BigDecimal((String) row[4]));
            product.setQuantity((Integer) row[5]);
            product.setAdmin(admin.get());
            productRepository.save(product);
        }
        log.info("Seeded {} demo products", CATALOG.length);
    }
}
