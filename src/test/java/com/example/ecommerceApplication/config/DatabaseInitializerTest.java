package com.example.ecommerceApplication.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.example.ecommerceApplication.model.Role;
import com.example.ecommerceApplication.model.User;
import com.example.ecommerceApplication.repository.UserRepository;
import com.example.ecommerceApplication.support.IntegrationTest;
import com.example.ecommerceApplication.support.TestFixtures;

@IntegrationTest
class DatabaseInitializerTest {

    @Autowired
    TestFixtures fixtures;
    @Autowired
    DatabaseInitializer initializer;
    @Autowired
    UserRepository userRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        fixtures.reset();
    }

    @Test
    void legacyPlainTextPasswordsAreRehashedAndStillWork() {
        User legacy = userRepository.save(new User("legacy", "legacy@example.com", "admin123", Role.CUSTOMER));

        initializer.run(null);

        String stored = userRepository.findById(legacy.getId()).orElseThrow().getPassword();
        assertThat(stored).startsWith("$2").isNotEqualTo("admin123");
        assertThat(passwordEncoder.matches("admin123", stored)).isTrue();
    }

    @Test
    void createsAdminFromConfiguredPasswordOnlyWhenMissing() {
        initializer.run(null);
        initializer.run(null);

        User admin = userRepository.findByUserName("admin").orElseThrow();
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(passwordEncoder.matches("admin-test-pass", admin.getPassword())).isTrue();
        assertThat(userRepository.count()).isEqualTo(1);
    }
}
