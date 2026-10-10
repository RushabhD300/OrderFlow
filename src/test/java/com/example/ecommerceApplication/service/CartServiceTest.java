package com.example.ecommerceApplication.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.ecommerceApplication.exception.InsufficientStockException;
import com.example.ecommerceApplication.exception.InvalidRequestException;
import com.example.ecommerceApplication.exception.ResourceNotFoundException;
import com.example.ecommerceApplication.model.Cart;
import com.example.ecommerceApplication.model.CartItems;
import com.example.ecommerceApplication.model.Product;
import com.example.ecommerceApplication.repository.CartRepository;
import com.example.ecommerceApplication.repository.ProductRepository;
import com.example.ecommerceApplication.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    @Mock
    CartRepository cartRepository;
    @Mock
    ProductRepository productRepository;
    @Mock
    UserRepository userRepository;
    @InjectMocks
    CartService cartService;

    private Cart cart;
    private Product product;

    @BeforeEach
    void setUp() {
        cart = new Cart();
        product = new Product();
        product.setId(7L);
        product.setName("Laptop");
        product.setQuantity(5);
        product.setPrice(new BigDecimal("100.00"));
        lenient().when(cartRepository.findByCustomerId(1L)).thenReturn(Optional.of(cart));
        lenient().when(cartRepository.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void addingTheSameProductTwiceMergesIntoOneLine() {
        when(productRepository.findByIdAndActiveTrue(7L)).thenReturn(Optional.of(product));

        cartService.addItem(1L, 7L, 2);
        cartService.addItem(1L, 7L, 3);

        assertThat(cart.getItems()).hasSize(1);
        assertThat(cart.getItems().get(0).getQuantity()).isEqualTo(5);
        assertThat(CartService.total(cart)).isEqualByComparingTo("500.00");
    }

    @Test
    void cannotAddMoreThanAvailableStockAcrossRequests() {
        when(productRepository.findByIdAndActiveTrue(7L)).thenReturn(Optional.of(product));
        cartService.addItem(1L, 7L, 4);

        assertThatThrownBy(() -> cartService.addItem(1L, 7L, 2))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("maximum available quantity for Laptop is 5");
        assertThat(cart.getItems().get(0).getQuantity()).isEqualTo(4);
    }

    @Test
    void rejectsNonPositiveQuantity() {
        assertThatThrownBy(() -> cartService.addItem(1L, 7L, 0)).isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void updatingToZeroRemovesTheLine() {
        CartItems item = new CartItems(10L, cart, product, 2);
        cart.getItems().add(item);

        cartService.updateItem(1L, 10L, 0);

        assertThat(cart.getItems()).isEmpty();
    }

    @Test
    void itemsOutsideTheCallersCartAreNotFound() {
        assertThatThrownBy(() -> cartService.removeItem(1L, 999L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
