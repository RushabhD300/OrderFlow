package com.example.ecommerce.config;

import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.example.ecommerce.model.Role;
import com.example.ecommerce.model.User;
import com.example.ecommerce.repository.UserRepository;

@Component
@Order(1)
public class DatabaseInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseInitializer.class);
    private static final Pattern BCRYPT = Pattern.compile("^\\$2[aby]?\\$\\d{2}\\$.{53}$");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminPassword;

    public DatabaseInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder,
            @Value("${app.admin.password:}") String adminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        rehashLegacyPasswords();
        createAdminIfMissing();
    }

    /** One-time upgrade for accounts created when passwords were stored in plain text. */
    void rehashLegacyPasswords() {
        int upgraded = 0;
        for (User user : userRepository.findAll()) {
            if (!BCRYPT.matcher(user.getPassword()).matches()) {
                user.setPassword(passwordEncoder.encode(user.getPassword()));
                upgraded++;
            }
        }
        if (upgraded > 0) {
            log.info("Re-hashed {} legacy plain-text password(s) with BCrypt", upgraded);
        }
    }

    void createAdminIfMissing() {
        if (userRepository.existsByRole(Role.ADMIN)) {
            return;
        }
        if (adminPassword.isBlank()) {
            log.warn("No admin account exists. Set ADMIN_PASSWORD to create one on the next start.");
            return;
        }
        userRepository.save(new User("admin", "admin@example.com", passwordEncoder.encode(adminPassword), Role.ADMIN));
        log.info("Admin user created");
    }
}
