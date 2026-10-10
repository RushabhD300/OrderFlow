package com.example.ecommerceApplication.controller;

import java.util.UUID;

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

import com.example.ecommerceApplication.dto.AddCartItemRequest;
import com.example.ecommerceApplication.dto.CheckoutRequest;
import com.example.ecommerceApplication.model.Cart;
import com.example.ecommerceApplication.security.AppUserDetails;
import com.example.ecommerceApplication.service.CartService;
import com.example.ecommerceApplication.service.CheckoutService;
import com.example.ecommerceApplication.service.CheckoutService.CheckoutResult;
import com.example.ecommerceApplication.service.OrderService;
import com.example.ecommerceApplication.service.ProductService;

import jakarta.validation.Valid;

// Access is restricted to CUSTOMER by SecurityConfig
@Controller
@RequestMapping("/customer")
public class CustomerController {

    private final ProductService productService;
    private final CartService cartService;
    private final CheckoutService checkoutService;
    private final OrderService orderService;

    public CustomerController(ProductService productService, CartService cartService,
            CheckoutService checkoutService, OrderService orderService) {
        this.productService = productService;
        this.cartService = cartService;
        this.checkoutService = checkoutService;
        this.orderService = orderService;
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal AppUserDetails user, Model model) {
        model.addAttribute("username", user.getUsername());
        model.addAttribute("products", productService.listActive());
        return "customer/dashboard";
    }

    @GetMapping("/cart")
    public String viewCart(@AuthenticationPrincipal AppUserDetails user, Model model) {
        Cart cart = cartService.getCart(user.getId());
        model.addAttribute("cart", cart);
        model.addAttribute("total", CartService.total(cart));
        // Rendered into the checkout form: resubmitting or double-clicking reuses the same key
        model.addAttribute("idempotencyKey", UUID.randomUUID().toString());
        return "customer/cart";
    }

    @PostMapping("/cart/add")
    public String addToCart(@AuthenticationPrincipal AppUserDetails user, @Valid @ModelAttribute AddCartItemRequest form,
            RedirectAttributes redirect) {
        cartService.addItem(user.getId(), form.productId(), form.quantity());
        redirect.addFlashAttribute("success", "Item added to your cart.");
        return "redirect:/customer/cart";
    }

    @PostMapping("/cart/update")
    public String updateCartItem(@AuthenticationPrincipal AppUserDetails user, @RequestParam Long itemId,
            @RequestParam Integer quantity) {
        cartService.updateItem(user.getId(), itemId, quantity);
        return "redirect:/customer/cart";
    }

    @PostMapping("/cart/remove/{itemId}")
    public String removeCartItem(@AuthenticationPrincipal AppUserDetails user, @PathVariable Long itemId) {
        cartService.removeItem(user.getId(), itemId);
        return "redirect:/customer/cart";
    }

    @PostMapping("/checkout")
    public String checkout(@AuthenticationPrincipal AppUserDetails user, @RequestParam String idempotencyKey,
            @Valid @ModelAttribute CheckoutRequest payment, RedirectAttributes redirect) {
        CheckoutResult result = checkoutService.checkout(user.getId(), idempotencyKey, payment.toCard());
        Long orderId = result.order().getId();
        redirect.addFlashAttribute("success", result.created()
                ? "Order #" + orderId + " has been placed and paid. Thank you!"
                : "Order #" + orderId + " was already placed. You have not been charged twice.");
        return "redirect:/customer/orders";
    }

    @GetMapping("/orders")
    public String viewOrders(@AuthenticationPrincipal AppUserDetails user, Model model) {
        model.addAttribute("orders", orderService.forCustomer(user.getId()));
        return "customer/orders";
    }
}
