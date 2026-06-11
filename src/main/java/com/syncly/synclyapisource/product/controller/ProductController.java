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
import org.springframework.http.ResponseEntity;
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
    public Mono<ResponseEntity<ApiResponse<List<ProductResponse>>>> list(
            ProductListFilter filter, Authentication auth) {
        UUID userId = userId(auth);
        return productService.getProducts(userId, filter)
                .map(page -> ResponseEntity.ok(ApiResponse.success(page.getItems(), page.getMeta())));
    }

    @GetMapping("/{id}")
    public Mono<ResponseEntity<ApiResponse<ProductResponse>>> get(
            @PathVariable UUID id, Authentication auth) {
        return productService.getProduct(id, userId(auth))
                .map(p -> ResponseEntity.ok(ApiResponse.success(p)));
    }

    @PostMapping
    public Mono<ResponseEntity<ApiResponse<ProductResponse>>> create(
            @Valid @RequestBody ProductRequest request, Authentication auth) {
        return productService.createProduct(userId(auth), request)
                .map(p -> ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(p)));
    }

    @PutMapping("/{id}")
    public Mono<ResponseEntity<ApiResponse<ProductResponse>>> update(
            @PathVariable UUID id,
            @Valid @RequestBody ProductRequest request,
            Authentication auth) {
        return productService.updateProduct(id, userId(auth), request)
                .map(p -> ResponseEntity.ok(ApiResponse.success(p)));
    }

    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> delete(@PathVariable UUID id, Authentication auth) {
        return productService.deleteProduct(id, userId(auth))
                .thenReturn(ResponseEntity.<Void>noContent().build());
    }

    // ── Inventory ─────────────────────────────────────────────────────────────

    @GetMapping("/{id}/inventory")
    public Mono<ResponseEntity<ApiResponse<InventoryResponse>>> getInventory(
            @PathVariable UUID id, Authentication auth) {
        return inventoryService.getInventory(id, userId(auth))
                .map(inv -> ResponseEntity.ok(ApiResponse.success(inv)));
    }

    @PutMapping("/{id}/inventory")
    public Mono<ResponseEntity<ApiResponse<InventoryResponse>>> setInventory(
            @PathVariable UUID id,
            @Valid @RequestBody SetInventoryRequest request,
            Authentication auth) {
        return inventoryService.setInventory(id, userId(auth), request)
                .map(inv -> ResponseEntity.ok(ApiResponse.success(inv)));
    }

    @PostMapping("/{id}/inventory/adjust")
    public Mono<ResponseEntity<ApiResponse<InventoryResponse>>> adjustInventory(
            @PathVariable UUID id,
            @Valid @RequestBody AdjustInventoryRequest request,
            Authentication auth) {
        return inventoryService.adjustInventory(id, userId(auth), request)
                .map(inv -> ResponseEntity.ok(ApiResponse.success(inv)));
    }

    // ── Mappings ──────────────────────────────────────────────────────────────

    @GetMapping("/{id}/mappings")
    public Mono<ResponseEntity<ApiResponse<List<ProductMappingResponse>>>> getMappings(
            @PathVariable UUID id, Authentication auth) {
        return productService.getMappings(id, userId(auth))
                .collectList()
                .map(list -> ResponseEntity.ok(ApiResponse.success(list)));
    }

    @PostMapping("/{id}/mappings")
    public Mono<ResponseEntity<ApiResponse<ProductMappingResponse>>> addMapping(
            @PathVariable UUID id,
            @Valid @RequestBody ProductMappingRequest request,
            Authentication auth) {
        return productService.addMapping(id, userId(auth), request)
                .map(m -> ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(m)));
    }

    @DeleteMapping("/{id}/mappings/{mappingId}")
    public Mono<ResponseEntity<Void>> removeMapping(
            @PathVariable UUID id,
            @PathVariable UUID mappingId,
            Authentication auth) {
        return productService.removeMapping(mappingId, id, userId(auth))
                .thenReturn(ResponseEntity.<Void>noContent().build());
    }

    private UUID userId(Authentication auth) {
        return UUID.fromString(auth.getName());
    }
}
