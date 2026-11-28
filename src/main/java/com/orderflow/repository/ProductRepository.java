package com.orderflow.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.orderflow.model.Product;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    List<Product> findByActiveTrueOrderByIdAsc();

    Page<Product> findByActiveTrue(Pageable pageable);

    Optional<Product> findByIdAndActiveTrue(Long id);

    /**
     * Reserves stock atomically: the WHERE clause makes the database reject the update
     * (0 rows) instead of letting concurrent checkouts drive quantity below zero.
     */
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE Product p SET p.quantity = p.quantity - :qty, p.version = p.version + 1
            WHERE p.id = :id AND p.active = true AND p.quantity >= :qty""")
    int decrementStock(@Param("id") Long id, @Param("qty") int qty);

    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Product p SET p.quantity = p.quantity + :qty, p.version = p.version + 1 WHERE p.id = :id")
    int incrementStock(@Param("id") Long id, @Param("qty") int qty);
}
