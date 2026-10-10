package com.example.ecommerceApplication.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.ecommerceApplication.dao.OrderDAO;
import com.example.ecommerceApplication.dao.ProductDAO;
import com.example.ecommerceApplication.dao.UserDAO;
import com.example.ecommerceApplication.model.DeliveryStatus;
import com.example.ecommerceApplication.model.Order;
import com.example.ecommerceApplication.model.Product;
import com.example.ecommerceApplication.model.ProductType;
import com.example.ecommerceApplication.model.Role;
import com.example.ecommerceApplication.model.User;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.List;

@Controller
@RequestMapping("/admin")
public class AdminController {

    @Autowired
    private ProductDAO productDAO;

    @Autowired
    private UserDAO userDAO;
    
    @Autowired
    private OrderDAO orderDAO;

    // Admin dashboard
    @GetMapping("/dashboard")
    public String dashboard(HttpSession session, Model model) {
        // Check if user is logged in and is an admin
        Long userId = (Long) session.getAttribute("userId");
        Role role = (Role) session.getAttribute("role");

        if (userId == null || role != Role.ADMIN) {
            return "redirect:/users/login";
        }

        List<Product> products = productDAO.findAll();
        model.addAttribute("products", products);

        return "admin/dashboard";
    }

    // Show product add form
    @GetMapping("/products/add")
    public String showAddProductForm(HttpSession session, Model model) {
        // Check if user is logged in and is an admin
        Long userId = (Long) session.getAttribute("userId");
        Role role = (Role) session.getAttribute("role");

        if (userId == null || role != Role.ADMIN) {
            return "redirect:/users/login";
        }

        model.addAttribute("productTypes", ProductType.values());

        return "admin/add-product";
    }

    // Add a new product
    @PostMapping("/products/add")
    public String addProduct(
            @RequestParam String name,
            @RequestParam String description,
            @RequestParam ProductType type,
            @RequestParam Integer quantity,
            @RequestParam BigDecimal price,
            @RequestParam String brandName,
            HttpSession session) {

        // Check if user is logged in and is an admin
        Long userId = (Long) session.getAttribute("userId");
        Role role = (Role) session.getAttribute("role");

        if (userId == null || role != Role.ADMIN) {
            return "redirect:/users/login";
        }

        User admin = userDAO.findById(userId);

        Product product = new Product();
        product.setName(name);
        product.setDescription(description);
        product.setType(type);
        product.setQuantity(quantity);
        product.setPrice(price);
        product.setBrandName(brandName);
        product.setAdmin(admin);

        productDAO.save(product);

        return "redirect:/admin/dashboard";
    }

    // Delete a product
    @GetMapping("/products/delete/{id}")
    public String deleteProduct(@PathVariable Long id, HttpSession session) {
        // Check if user is logged in and is an admin
        Long userId = (Long) session.getAttribute("userId");
        Role role = (Role) session.getAttribute("role");

        if (userId == null || role != Role.ADMIN) {
            return "redirect:/users/login";
        }

        productDAO.delete(id);

        return "redirect:/admin/dashboard";
    }
    
    @GetMapping("/orders")
    public String viewOrders(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String customer,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo,
            HttpSession session, 
            Model model) {
        
        // Check if user is logged in and is an admin
        Long userId = (Long) session.getAttribute("userId");
        Role role = (Role) session.getAttribute("role");
        
        if (userId == null || role != Role.ADMIN) {
            return "redirect:/users/login";
        }
        
        List<Order> orders;
        
        // Apply filters if provided
        if (status != null && !status.isEmpty() || 
            customer != null && !customer.isEmpty() || 
            dateFrom != null && !dateFrom.isEmpty() || 
            dateTo != null && !dateTo.isEmpty()) {
            
            orders = orderDAO.findWithFilters(status, customer, dateFrom, dateTo);
        } else {
            orders = orderDAO.findAll();
        }
        
        model.addAttribute("orders", orders);
        
        return "admin/orders";
    }
    
    @PostMapping("/orders/update-status")
    public String updateOrderStatus(
            @RequestParam Long orderId,
            @RequestParam String status, // Changed from DeliveryStatus to String
            HttpSession session,
            RedirectAttributes redirectAttributes) {
        
        // Check if user is logged in and is an admin
        Long userId = (Long) session.getAttribute("userId");
        Role role = (Role) session.getAttribute("role");
        
        if (userId == null || role != Role.ADMIN) {
            return "redirect:/users/login";
        }
        
        Order order = orderDAO.findById(orderId);
        
        if (order != null) {
            // Convert String to DeliveryStatus
            DeliveryStatus newStatus;
            try {
                newStatus = DeliveryStatus.valueOf(status);
                // Only allow PENDING or DELIVERED
                if (newStatus == DeliveryStatus.PENDING || newStatus == DeliveryStatus.DELIVERED) {
                    order.setStatus(newStatus);
                    orderDAO.save(order);
                    
                    redirectAttributes.addFlashAttribute("success", 
                        "Order #" + orderId + " status updated to " + newStatus);
                }
            } catch (IllegalArgumentException e) {
                // Invalid status value, ignore this update
            }
        }
        
        return "redirect:/admin/orders";
    }
}
