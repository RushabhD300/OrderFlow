package com.orderflow.service;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.orderflow.dto.response.PageResponse;
import com.orderflow.dto.response.ProductResponse;
import com.orderflow.model.ProductType;

/**
 * Read-through cache for the public catalog API, the most frequently hit endpoints.
 *
 * Entries are immutable response DTOs, never JPA entities. They expire after a few seconds
 * (spring.cache.caffeine.spec) and every admin write evicts them immediately (see ProductService).
 * Stock shown in the catalog can therefore lag a checkout by up to the TTL, which is acceptable:
 * checkout never reads this cache, and its conditional UPDATE is what actually prevents overselling.
 */
@Service
public class CatalogService {

    public static final String CATALOG_PAGES = "catalogPages";
    public static final String CATALOG_ITEMS = "catalogItems";

    private final ProductService productService;

    public CatalogService(ProductService productService) {
        this.productService = productService;
    }

    @Cacheable(cacheNames = CATALOG_PAGES,
            key = "{#text == null ? '' : #text.trim().toLowerCase(), #type, #pageable.pageNumber, #pageable.pageSize, #pageable.sort}")
    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> search(String text, ProductType type, Pageable pageable) {
        return PageResponse.from(productService.searchActive(text, type, pageable), ProductResponse::from);
    }

    @Cacheable(cacheNames = CATALOG_ITEMS, key = "#id")
    @Transactional(readOnly = true)
    public ProductResponse get(Long id) {
        return ProductResponse.from(productService.getActive(id));
    }
}
