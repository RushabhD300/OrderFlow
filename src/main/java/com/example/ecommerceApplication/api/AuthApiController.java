package com.example.ecommerceApplication.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.ecommerceApplication.dto.RegisterRequest;
import com.example.ecommerceApplication.dto.UserResponse;
import com.example.ecommerceApplication.security.AppUserDetails;
import com.example.ecommerceApplication.service.UserService;

import jakarta.validation.Valid;

/**
 * Registration and the current user. To log in, POST username/password (form-encoded, with the
 * CSRF token) to /users/login with "Accept: application/json"; to log out, POST /users/logout.
 */
@RestController
public class AuthApiController {

    private final UserService userService;

    public AuthApiController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/api/v1/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return UserResponse.from(userService.register(request));
    }

    @GetMapping("/api/v1/me")
    public UserResponse me(@AuthenticationPrincipal AppUserDetails user) {
        return UserResponse.from(userService.getById(user.getId()));
    }
}
