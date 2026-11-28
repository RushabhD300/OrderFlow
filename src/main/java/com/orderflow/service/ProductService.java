package com.orderflow.service;

import java.util.List;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.orderflow.dto.request.ProductRequest;
import com.orderflow.exception.ResourceNotFoundException;
import com.orderflow.model.Product;
import com.orderflow.model.ProductType;
import com.orderflow.repository.CartItemRepository;
import com.orderflow.repository.ProductRepository;
import com.orderflow.repository.ProductSpecifications;
import com.orderflow.repository.UserRepository;

@Service
@Transactional(readOnly = true)
public class ProductService {

    private final ProductRepository productRepository;
    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;

    public ProductService(ProductRepository productRepository, CartItemRepository cartItemRepository,
            UserRepository userRepository) {
        this.productRepository = productRepository;
        this.cartItemRepository = cartItemRepository;
        this.userRepository = userRepository;
    }

    public List<Product> listActive() {
        return productRepository.findByActiveTrueOrderByIdAsc();
    }

    public Page<Product> listActive(Pageable pageable) {
        return productRepository.findByActiveTrue(pageable);
    }

    public Page<Product> searchActive(String text, ProductType type, Pageable pageable) {
        return productRepository.findAll(ProductSpecifications.activeMatching(text, type), pageable);
    }

    public Product getActive(Long id) {
        return productRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = CatalogService.CATALOG_PAGES, allEntries = true),
            @CacheEvict(cacheNames = CatalogService.CATALOG_ITEMS, allEntries = true) })
    @Transactional
    public Product create(ProductRequest request, Long adminId) {
        Product product = new Product();
        apply(product, request);
        product.setAdmin(userRepository.getReferenceById(adminId));
        return productRepository.save(product);
    }

    /**
     * @param expectedVersion version the editor loaded; a mismatch means someone else saved first
     *                        (lost-update protection). Null skips the check.
     */
    @Caching(evict = {
            @CacheEvict(cacheNames = CatalogService.CATALOG_PAGES, allEntries = true),
            @CacheEvict(cacheNames = CatalogService.CATALOG_ITEMS, allEntries = true) })
    @Transactional
    public Product update(Long id, ProductRequest request, Long expectedVersion) {
        Product product = getActive(id);
        if (expectedVersion != null && !expectedVersion.equals(product.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(Product.class, id);
        }
        apply(product, request);
        return product;
    }

    /** Soft delete: past orders keep their product reference; open carts drop the item. */
    @Caching(evict = {
            @CacheEvict(cacheNames = CatalogService.CATALOG_PAGES, allEntries = true),
            @CacheEvict(cacheNames = CatalogService.CATALOG_ITEMS, allEntries = true) })
    @Transactional
    public void delete(Long id) {
        Product product = getActive(id);
        product.setActive(false);
        cartItemRepository.deleteByProductId(id);
    }

    private static void apply(Product product, ProductRequest request) {
        product.setName(request.name().trim());
        product.setDescription(request.description().trim());
        product.setType(request.type());
        product.setQuantity(request.quantity());
        product.setPrice(request.price());
        product.setBrandName(request.brandName().trim());
    }
}
