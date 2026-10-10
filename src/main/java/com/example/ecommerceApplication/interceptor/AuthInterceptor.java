package com.example.ecommerceApplication.interceptor;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;

import com.example.ecommerceApplication.model.Role;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        HttpSession session = request.getSession();
        String requestURI = request.getRequestURI();
        
        // Allow access to login and register pages for everyone
        if (requestURI.contains("/users/login") || requestURI.contains("/users/register")) {
            return true;
        }
        
        // Check if user is logged in
        Long userId = (Long) session.getAttribute("userId");
        if (userId == null) {
            response.sendRedirect("/users/login");
            return false;
        }
        
        // Check authorization based on role
        Role role = (Role) session.getAttribute("role");
        
        // Admin can access admin pages
        if (requestURI.startsWith("/admin")) {
            if (role == Role.ADMIN) {
                return true;
            } else {
                response.sendRedirect("/customer/dashboard");
                return false;
            }
        }
        
        // Customer can access customer pages
        if (requestURI.startsWith("/customer")) {
            if (role == Role.CUSTOMER) {
                return true;
            } else {
                response.sendRedirect("/admin/dashboard");
                return false;
            }
        }
        
        // For other pages, allow access if logged in
        return true;
    }

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView modelAndView) throws Exception {
        // Can add common attributes to all views here if needed
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {
        // Clean up code if needed
    }
}
