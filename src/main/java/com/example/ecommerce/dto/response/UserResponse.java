package com.example.ecommerce.dto.response;

import com.example.ecommerce.model.Role;
import com.example.ecommerce.model.User;

public record UserResponse(Long id, String username, String email, Role role) {

    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getUserName(), u.getEmail(), u.getRole());
    }
}
