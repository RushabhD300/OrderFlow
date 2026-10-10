package com.example.ecommerceApplication.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.example.ecommerceApplication.security.AppUserDetails;
import com.example.ecommerceApplication.security.LoginHandlers;

@Controller
public class MainController {

    @GetMapping("/main")
    public String mainPage(@AuthenticationPrincipal AppUserDetails user, Model model) {
        model.addAttribute("username", user.getUsername());
        model.addAttribute("role", user.getRole().name());
        return "main";
    }

    // Send each role to its own dashboard
    @GetMapping("/")
    public String home(@AuthenticationPrincipal AppUserDetails user) {
        return "redirect:" + LoginHandlers.homeFor(user.getRole());
    }
}
