package com.example.ecommerceApplication.api;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.ecommerceApplication.dto.AddCartItemRequest;
import com.example.ecommerceApplication.dto.CartResponse;
import com.example.ecommerceApplication.dto.UpdateCartItemRequest;
import com.example.ecommerceApplication.model.Cart;
import com.example.ecommerceApplication.security.AppUserDetails;
import com.example.ecommerceApplication.service.CartService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/cart")
public class CartApiController {

    private final CartService cartService;

    public CartApiController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public CartResponse get(@AuthenticationPrincipal AppUserDetails user) {
        return toResponse(cartService.getCart(user.getId()));
    }

    @PostMapping("/items")
    public CartResponse add(@AuthenticationPrincipal AppUserDetails user, @Valid @RequestBody AddCartItemRequest request) {
        return toResponse(cartService.addItem(user.getId(), request.productId(), request.quantity()));
    }

    @PatchMapping("/items/{itemId}")
    public CartResponse update(@AuthenticationPrincipal AppUserDetails user, @PathVariable Long itemId,
            @Valid @RequestBody UpdateCartItemRequest request) {
        return toResponse(cartService.updateItem(user.getId(), itemId, request.quantity()));
    }

    @DeleteMapping("/items/{itemId}")
    public CartResponse remove(@AuthenticationPrincipal AppUserDetails user, @PathVariable Long itemId) {
        return toResponse(cartService.removeItem(user.getId(), itemId));
    }

    private static CartResponse toResponse(Cart cart) {
        return CartResponse.from(cart, CartService.total(cart));
    }
}
