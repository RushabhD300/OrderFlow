package com.example.ecommerce.service;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.ecommerce.exception.InsufficientStockException;
import com.example.ecommerce.exception.InvalidRequestException;
import com.example.ecommerce.exception.ResourceNotFoundException;
import com.example.ecommerce.model.Cart;
import com.example.ecommerce.model.CartItem;
import com.example.ecommerce.model.Product;
import com.example.ecommerce.repository.CartRepository;
import com.example.ecommerce.repository.ProductRepository;
import com.example.ecommerce.repository.UserRepository;

@Service
@Transactional
public class CartService {

    private final CartRepository cartRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    public CartService(CartRepository cartRepository, ProductRepository productRepository,
            UserRepository userRepository) {
        this.cartRepository = cartRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    public Cart getCart(Long customerId) {
        return cartRepository.findByCustomerId(customerId).orElseGet(() -> {
            Cart cart = new Cart();
            cart.setCustomer(userRepository.getReferenceById(customerId));
            return cartRepository.save(cart);
        });
    }

    public static BigDecimal total(Cart cart) {
        return cart.getItems().stream()
                .map(item -> item.getProduct().getPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public Cart addItem(Long customerId, Long productId, int quantity) {
        if (quantity <= 0) {
            throw new InvalidRequestException("Quantity must be greater than zero!");
        }
        Product product = productRepository.findByIdAndActiveTrue(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found!"));
        Cart cart = getCart(customerId);

        CartItem existing = cart.getItems().stream()
                .filter(item -> item.getProduct().getId().equals(productId))
                .findFirst()
                .orElse(null);
        int newQuantity = (existing == null ? 0 : existing.getQuantity()) + quantity;
        if (newQuantity > product.getQuantity()) {
            throw new InsufficientStockException("Sorry! The maximum available quantity for "
                    + product.getName() + " is " + product.getQuantity());
        }

        if (existing != null) {
            existing.setQuantity(newQuantity);
        } else {
            CartItem item = new CartItem();
            item.setProduct(product);
            item.setQuantity(quantity);
            cart.addItem(item);
        }
        return cartRepository.save(cart);
    }

    /** A quantity of 0 removes the line. */
    public Cart updateItem(Long customerId, Long itemId, int quantity) {
        if (quantity < 0) {
            throw new InvalidRequestException("Quantity cannot be negative");
        }
        Cart cart = getCart(customerId);
        CartItem item = findOwnedItem(cart, itemId);
        if (quantity == 0) {
            cart.removeItem(item);
        } else if (quantity > item.getProduct().getQuantity()) {
            throw new InsufficientStockException("Not enough stock available for " + item.getProduct().getName());
        } else {
            item.setQuantity(quantity);
        }
        return cartRepository.save(cart);
    }

    public Cart removeItem(Long customerId, Long itemId) {
        Cart cart = getCart(customerId);
        cart.removeItem(findOwnedItem(cart, itemId));
        return cartRepository.save(cart);
    }

    // Only items in the caller's own cart are visible; anything else is reported as not found
    private static CartItem findOwnedItem(Cart cart, Long itemId) {
        return cart.getItems().stream()
                .filter(item -> item.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found"));
    }
}
