package com.example.ecommerceApplication.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.example.ecommerceApplication.model.CartItems;

public interface CartItemRepository extends JpaRepository<CartItems, Long> {

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM CartItems ci WHERE ci.product.id = :productId")
    int deleteByProductId(@Param("productId") Long productId);
}
