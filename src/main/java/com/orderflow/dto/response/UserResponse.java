package com.orderflow.dto.response;

import com.orderflow.model.Role;
import com.orderflow.model.User;

public record UserResponse(Long id, String username, String email, Role role) {

    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getUserName(), u.getEmail(), u.getRole());
    }
}
