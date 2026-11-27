package com.orderflow.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.orderflow.model.Role;
import com.orderflow.model.User;
import com.orderflow.repository.CartRepository;
import com.orderflow.repository.ProductRepository;
import com.orderflow.repository.UserRepository;
import com.orderflow.support.IntegrationTest;
import com.orderflow.support.TestFixtures;

@IntegrationTest
class DemoDataSeederTest {

    @Autowired
    TestFixtures fixtures;
    @Autowired
    UserRepository userRepository;
    @Autowired
    CartRepository cartRepository;
    @Autowired
    ProductRepository productRepository;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    ApplicationContext context;

    @BeforeEach
    void setUp() {
        fixtures.reset();
    }

    @Test
    void isOffUnlessDemoModeIsEnabled() {
        assertThat(context.getBeansOfType(DemoDataSeeder.class)).isEmpty();
    }

    @Test
    void seedsDemoCustomerAndCatalogOnceIntoAnEmptyDatabase() {
        fixtures.admin();
        DemoDataSeeder seeder = seeder("demo-pass");

        seeder.run(null);
        long products = productRepository.count();
        seeder.run(null);

        User demo = userRepository.findByUserName("demo").orElseThrow();
        assertThat(demo.getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(passwordEncoder.matches("demo-pass", demo.getPassword())).isTrue();
        assertThat(cartRepository.findByCustomerId(demo.getId())).isPresent();
        assertThat(products).isEqualTo(8);
        assertThat(productRepository.count()).isEqualTo(products);
    }

    @Test
    void skipsWhatItCannotCreateSafely() {
        seeder("").run(null);

        assertThat(userRepository.existsByUserName("demo")).isFalse();
        assertThat(productRepository.count()).isZero();
    }

    private DemoDataSeeder seeder(String password) {
        return new DemoDataSeeder(userRepository, cartRepository, productRepository, passwordEncoder, password);
    }
}
