package com.example.ecommerceApplication.security;

import java.io.IOException;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.ecommerceApplication.model.Role;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Form login for both clients: browsers are redirected to their role's dashboard,
 * JSON clients (the future React app) get a status code and a small body instead.
 */
@Component
public class LoginHandlers implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

    private final ObjectMapper objectMapper;

    public LoginHandlers(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException {
        AppUserDetails user = (AppUserDetails) authentication.getPrincipal();
        if (wantsJson(request)) {
            writeJson(response, HttpStatus.OK,
                    Map.of("id", user.getId(), "username", user.getUsername(), "role", user.getRole()));
        } else {
            response.sendRedirect(homeFor(user.getRole()));
        }
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException exception) throws IOException {
        if (wantsJson(request)) {
            writeJson(response, HttpStatus.UNAUTHORIZED, Map.of("error", "Invalid username or password"));
        } else {
            response.sendRedirect("/users/login?error");
        }
    }

    public static String homeFor(Role role) {
        return role == Role.ADMIN ? "/admin/dashboard" : "/customer/dashboard";
    }

    static boolean wantsJson(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        return (accept != null && accept.contains(MediaType.APPLICATION_JSON_VALUE))
                || request.getRequestURI().startsWith("/api/");
    }

    private void writeJson(HttpServletResponse response, HttpStatus status, Object body) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
