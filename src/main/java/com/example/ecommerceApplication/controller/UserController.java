package com.example.ecommerceApplication.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import com.example.ecommerceApplication.dto.RegisterRequest;
import com.example.ecommerceApplication.exception.BusinessException;
import com.example.ecommerceApplication.service.UserService;

import jakarta.validation.Valid;

// Login (POST /users/login) and logout (POST /users/logout) are handled by Spring Security
@Controller
@RequestMapping("/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    @GetMapping("/register")
    public String registerPage() {
        return "register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterRequest form, BindingResult binding, Model model) {
        if (binding.hasErrors()) {
            FieldError error = binding.getFieldError();
            model.addAttribute("error", error != null ? error.getField() + " " + error.getDefaultMessage() : "Invalid input");
            return "register";
        }
        try {
            userService.register(form);
        } catch (BusinessException e) {
            model.addAttribute("error", e.getMessage());
            return "register";
        }
        return "redirect:/users/login?registered";
    }
}
