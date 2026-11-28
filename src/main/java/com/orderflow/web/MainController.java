package com.orderflow.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.orderflow.security.AppUserDetails;

@Controller
public class MainController {

    @GetMapping("/main")
    public String mainPage(@AuthenticationPrincipal AppUserDetails user, Model model) {
        model.addAttribute("username", user.getUsername());
        model.addAttribute("role", user.getRole().name());
        return "main";
    }

    // The React storefront is the front door. The JSP pages stay at their own paths (/users/login,
    // /main and the role dashboards), and JSP logins still land on the role's dashboard.
    @GetMapping("/")
    public String home() {
        return "redirect:/app/";
    }
}
