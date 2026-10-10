package com.example.ecommerceApplication.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.ecommerceApplication.dto.OrderFilter;
import com.example.ecommerceApplication.dto.ProductRequest;
import com.example.ecommerceApplication.model.DeliveryStatus;
import com.example.ecommerceApplication.model.Order;
import com.example.ecommerceApplication.model.PaymentStatus;
import com.example.ecommerceApplication.model.Product;
import com.example.ecommerceApplication.model.ProductType;
import com.example.ecommerceApplication.security.AppUserDetails;
import com.example.ecommerceApplication.service.OrderService;
import com.example.ecommerceApplication.service.ProductService;

import jakarta.validation.Valid;

// Access is restricted to ADMIN by SecurityConfig
@Controller
@RequestMapping("/admin")
public class AdminController {

    private final ProductService productService;
    private final OrderService orderService;

    public AdminController(ProductService productService, OrderService orderService) {
        this.productService = productService;
        this.orderService = orderService;
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        model.addAttribute("products", productService.listActive());
        return "admin/dashboard";
    }

    @GetMapping("/products/add")
    public String showAddProductForm(Model model) {
        model.addAttribute("productTypes", ProductType.values());
        return "admin/product-form";
    }

    @PostMapping("/products/add")
    public String addProduct(@Valid @ModelAttribute ProductRequest form, @AuthenticationPrincipal AppUserDetails admin,
            RedirectAttributes redirect) {
        Product product = productService.create(form, admin.getId());
        redirect.addFlashAttribute("success", product.getName() + " was added.");
        return "redirect:/admin/dashboard";
    }

    @GetMapping("/products/{id}/edit")
    public String showEditProductForm(@PathVariable Long id, Model model) {
        model.addAttribute("product", productService.getActive(id));
        model.addAttribute("productTypes", ProductType.values());
        return "admin/product-form";
    }

    @PostMapping("/products/{id}/edit")
    public String editProduct(@PathVariable Long id, @Valid @ModelAttribute ProductRequest form,
            @RequestParam(required = false) Long version, RedirectAttributes redirect) {
        Product product = productService.update(id, form, version);
        redirect.addFlashAttribute("success", product.getName() + " was updated.");
        return "redirect:/admin/dashboard";
    }

    // POST, not GET: state changes must not be triggerable by a link, prefetch or crawler
    @PostMapping("/products/{id}/delete")
    public String deleteProduct(@PathVariable Long id, RedirectAttributes redirect) {
        productService.delete(id);
        redirect.addFlashAttribute("success", "Product #" + id + " was removed from the catalog.");
        return "redirect:/admin/dashboard";
    }

    @GetMapping("/orders")
    public String viewOrders(
            @RequestParam(required = false) DeliveryStatus status,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(required = false) String customer,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            Model model) {
        OrderFilter filter = new OrderFilter(status, paymentStatus, customer, dateFrom, dateTo);
        model.addAttribute("orders", orderService.search(filter));
        model.addAttribute("deliveryStatuses", DeliveryStatus.values());
        model.addAttribute("paymentStatuses", PaymentStatus.values());
        return "admin/orders";
    }

    @PostMapping("/orders/update-status")
    public String updateOrderStatus(@RequestParam Long orderId, @RequestParam DeliveryStatus status,
            RedirectAttributes redirect) {
        Order order = orderService.updateDeliveryStatus(orderId, status);
        redirect.addFlashAttribute("success", "Order #" + orderId + " status updated to " + order.getDeliveryStatus());
        return "redirect:/admin/orders";
    }
}
