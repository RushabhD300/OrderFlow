package com.example.ecommerceApplication.api;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Server-chosen sorting and a bounded page size, so clients cannot sort by arbitrary columns. */
final class ApiPaging {

    static final int MAX_SIZE = 100;

    private ApiPaging() {
    }

    static Pageable of(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_SIZE), sort);
    }
}
