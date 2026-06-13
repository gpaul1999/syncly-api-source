package com.syncly.synclyapisource.product.controller;

import com.syncly.synclyapisource.common.response.ApiResponse;
import com.syncly.synclyapisource.inventory.dto.AdjustInventoryRequest;
import com.syncly.synclyapisource.inventory.dto.InventoryResponse;
import com.syncly.synclyapisource.inventory.dto.SetInventoryRequest;
import com.syncly.synclyapisource.inventory.service.InventoryService;
import com.syncly.synclyapisource.product.dto.*;
import com.syncly.synclyapisource.product.service.ProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;
    private final InventoryService inventoryService;

    // ── Product CRUD ──────────────────────────────────────────────────────────

    @GetMapping
    public Mono<ApiResponse<List<ProductResponse>>> list(
            ProductListFilter filter, Authentication auth) {
        return productService.getProducts(userId(auth), filter)
                .map(page -> ApiResponse.success(page.getItems(), page.getMeta()));
    }

    @GetMapping("/{id}")
    public Mono<ApiResponse<ProductResponse>> get(
            @PathVariable UUID id, Authentication auth) {
        return productService.getProduct(id, userId(auth)).map(ApiResponse::success);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<ApiResponse<ProductResponse>> create(
            @Valid @RequestBody ProductRequest request, Authentication auth) {
        return productService.createProduct(userId(auth), request).map(ApiResponse::success);
    }

    @PutMapping("/{id}")
    public Mono<ApiResponse<ProductResponse>> update(
            @PathVariable UUID id,
            @Valid @RequestBody ProductRequest request,
            Authentication auth) {
        return productService.updateProduct(id, userId(auth), request).map(ApiResponse::success);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> delete(@PathVariable UUID id, Authentication auth) {
        return productService.deleteProduct(id, userId(auth));
    }

    // ── Inventory ─────────────────────────────────────────────────────────────

    @GetMapping("/{id}/inventory")
    public Mono<ApiResponse<InventoryResponse>> getInventory(
            @PathVariable UUID id, Authentication auth) {
        return inventoryService.getInventory(id, userId(auth)).map(ApiResponse::success);
    }

    @PutMapping("/{id}/inventory")
    public Mono<ApiResponse<InventoryResponse>> setInventory(
            @PathVariable UUID id,
            @Valid @RequestBody SetInventoryRequest request,
            Authentication auth) {
        return inventoryService.setInventory(id, userId(auth), request).map(ApiResponse::success);
    }

    @PostMapping("/{id}/inventory/adjust")
    public Mono<ApiResponse<InventoryResponse>> adjustInventory(
            @PathVariable UUID id,
            @Valid @RequestBody AdjustInventoryRequest request,
            Authentication auth) {
        return inventoryService.adjustInventory(id, userId(auth), request).map(ApiResponse::success);
    }

    // ── Mappings ──────────────────────────────────────────────────────────────

    @GetMapping("/{id}/mappings")
    public Mono<ApiResponse<List<ProductMappingResponse>>> getMappings(
            @PathVariable UUID id, Authentication auth) {
        return productService.getMappings(id, userId(auth))
                .collectList()
                .map(ApiResponse::success);
    }

    @PostMapping("/{id}/mappings")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<ApiResponse<ProductMappingResponse>> addMapping(
            @PathVariable UUID id,
            @Valid @RequestBody ProductMappingRequest request,
            Authentication auth) {
        return productService.addMapping(id, userId(auth), request).map(ApiResponse::success);
    }

    @DeleteMapping("/{id}/mappings/{mappingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> removeMapping(
            @PathVariable UUID id,
            @PathVariable UUID mappingId,
            Authentication auth) {
        return productService.removeMapping(mappingId, id, userId(auth));
    }

    private UUID userId(Authentication auth) {
        return UUID.fromString(auth.getName());
    }
}
