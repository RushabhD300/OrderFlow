package com.orderflow.web;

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

import com.orderflow.dto.request.AddCartItemRequest;
import com.orderflow.dto.request.CheckoutRequest;
import com.orderflow.model.Cart;
import com.orderflow.model.PaymentStatus;
import com.orderflow.security.AppUserDetails;
import com.orderflow.service.CartService;
import com.orderflow.service.CheckoutService;
import com.orderflow.service.CheckoutService.CheckoutResult;
import com.orderflow.service.OrderService;
import com.orderflow.service.ProductService;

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
        CheckoutResult result = checkoutService.checkout(user.getId(), idempotencyKey, payment.toPaymentMethod());
        Long orderId = result.order().getId();
        String message;
        if (!result.created()) {
            message = "Order #" + orderId + " was already placed. You have not been charged twice.";
        } else if (result.order().getPaymentStatus() == PaymentStatus.PAID) {
            message = "Order #" + orderId + " has been placed and paid. Thank you!";
        } else {
            message = "Order #" + orderId + " is placed and its payment is being confirmed.";
        }
        redirect.addFlashAttribute("success", message);
        return "redirect:/customer/orders";
    }

    @GetMapping("/orders")
    public String viewOrders(@AuthenticationPrincipal AppUserDetails user, Model model) {
        model.addAttribute("orders", orderService.forCustomer(user.getId()));
        return "customer/orders";
    }
}
