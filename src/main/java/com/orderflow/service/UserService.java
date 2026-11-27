package com.orderflow.service;

import java.util.Locale;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.orderflow.dto.request.RegisterRequest;
import com.orderflow.exception.DuplicateResourceException;
import com.orderflow.exception.InvalidRequestException;
import com.orderflow.exception.ResourceNotFoundException;
import com.orderflow.model.Cart;
import com.orderflow.model.Role;
import com.orderflow.model.User;
import com.orderflow.repository.CartRepository;
import com.orderflow.repository.UserRepository;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final CartRepository cartRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, CartRepository cartRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.cartRepository = cartRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User register(RegisterRequest request) {
        if (!request.password().equals(request.confirmPassword())) {
            throw new InvalidRequestException("Passwords do not match");
        }
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);

        // Friendly messages for the common case; the unique constraints still guard concurrent sign-ups
        if (userRepository.existsByUserName(username)) {
            throw new DuplicateResourceException("Username already exists");
        }
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("Email already exists");
        }

        User user = new User(username, email, passwordEncoder.encode(request.password()), Role.CUSTOMER);
        userRepository.save(user);

        Cart cart = new Cart();
        cart.setCustomer(user);
        cartRepository.save(cart);

        return user;
    }

    @Transactional(readOnly = true)
    public User getById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
