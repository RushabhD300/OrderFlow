package com.example.ecommerceApplication.api;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.ecommerceApplication.dto.PageResponse;
import com.example.ecommerceApplication.dto.ProductRequest;
import com.example.ecommerceApplication.dto.ProductResponse;
import com.example.ecommerceApplication.security.AppUserDetails;
import com.example.ecommerceApplication.service.ProductService;

import jakarta.validation.Valid;

@RestController
public class ProductApiController {

    private final ProductService productService;

    public ProductApiController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/api/v1/products")
    public PageResponse<ProductResponse> list(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(productService.listActive(ApiPaging.of(page, size, Sort.by("id"))),
                ProductResponse::from);
    }

    @GetMapping("/api/v1/products/{id}")
    public ProductResponse get(@PathVariable Long id) {
        return ProductResponse.from(productService.getActive(id));
    }

    @PostMapping("/api/v1/admin/products")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponse create(@Valid @RequestBody ProductRequest request,
            @AuthenticationPrincipal AppUserDetails admin) {
        return ProductResponse.from(productService.create(request, admin.getId()));
    }

    /** Send the version you read as If-Match to reject the update if someone changed it since. */
    @PutMapping("/api/v1/admin/products/{id}")
    public ProductResponse update(@PathVariable Long id, @Valid @RequestBody ProductRequest request,
            @RequestHeader(name = "If-Match", required = false) Long expectedVersion) {
        return ProductResponse.from(productService.update(id, request, expectedVersion));
    }

    @DeleteMapping("/api/v1/admin/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        productService.delete(id);
    }
}
