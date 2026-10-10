package com.example.ecommerceApplication.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.ecommerceApplication.dao.CartDAO;
import com.example.ecommerceApplication.dao.UserDAO;
import com.example.ecommerceApplication.model.Cart;
import com.example.ecommerceApplication.model.Role;
import com.example.ecommerceApplication.model.User;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/users")
public class UserController {

    @Autowired
    private UserDAO userDAO;
    
    @Autowired
    private CartDAO cartDAO;
    
    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    @PostMapping("/login")
    public String login(@RequestParam String username,
                        @RequestParam String password,
                        HttpSession session,
                        Model model) {

        User user = userDAO.findByUsername(username);

        if (user != null && user.getPassword().equals(password)) {
            // Store user info in session
            session.setAttribute("userId", user.getId());
            session.setAttribute("username", user.getUserName());
            session.setAttribute("role", user.getRole());

            if (user.getRole() == Role.ADMIN) {
                return "redirect:/admin/dashboard";
            } else {
                // For Phase 2: Customer dashboard
                return "redirect:/customer/dashboard";
            }
        } else {
            model.addAttribute("error", "Invalid username or password");
            return "login";
        }
    }
    
    @GetMapping("/register")
    public String registerPage() {
        return "register";
    }
    
    @PostMapping("/register")
    public String register(@RequestParam String username,
                          @RequestParam String email,
                          @RequestParam String password,
                          @RequestParam String confirmPassword,
                          Model model) {
        
        // Validate for password input fields
        if (!password.equals(confirmPassword)) {
            model.addAttribute("error", "Passwords do not match");
            return "register";
        }
        
        // Check if username or email already exists
        if (userDAO.findByUsername(username) != null) {
            model.addAttribute("error", "Username already exists");
            return "register";
        }
        
        if (userDAO.findByEmail(email) != null) {
            model.addAttribute("error", "Email already exists");
            return "register";
        }
        
        // Create new user
        User user = new User();
        user.setUserName(username);
        user.setEmail(email);
        user.setPassword(password);
        user.setRole(Role.CUSTOMER);
        
        userDAO.save(user);
        
        // Create cart for the new user
        Cart cart = new Cart();
        cart.setCustomer(user);
        cartDAO.save(cart);
        
        model.addAttribute("success", "Registration successful. Please login.");
        return "login";
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/users/login";
    }
}