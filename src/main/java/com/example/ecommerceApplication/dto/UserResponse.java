package com.example.ecommerceApplication.dto;

import com.example.ecommerceApplication.model.Role;
import com.example.ecommerceApplication.model.User;

public record UserResponse(Long id, String username, String email, Role role) {

    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getUserName(), u.getEmail(), u.getRole());
    }
}
