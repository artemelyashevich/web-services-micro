package com.elyashevich.property_ms.controller;

import com.elyashevich.property_ms.dto.PropertyPage;
import com.elyashevich.property_ms.dto.PropertyRequest;
import com.elyashevich.property_ms.dto.PropertySort;
import com.elyashevich.property_ms.dto.PropertyView;
import com.elyashevich.property_ms.repository.PropertySearch;
import com.elyashevich.property_ms.service.PropertyService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/properties")
@RequiredArgsConstructor
@Slf4j
public class PropertyController {

    private final PropertyService service;

    @GetMapping
    public PropertyPage search(
        @RequestParam(required = false) @Size(max = 160) String q,
        @RequestParam(required = false) @Size(max = 120) String city,
        @RequestParam(required = false) @Min(0) Long minPriceCents,
        @RequestParam(required = false) @Min(0) Long maxPriceCents,
        @RequestParam(defaultValue = "NEWEST") PropertySort sort,
        @RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return service.search(new PropertySearch(q, city, minPriceCents, maxPriceCents), sort, page, size);
    }

    /** Returns active listings belonging to the authenticated user; the owner cannot be supplied by the caller. */
    @GetMapping("/mine")
    public PropertyPage mine(
        @AuthenticationPrincipal UUID ownerId,
        @RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return service.searchOwned(ownerId, page, size);
    }

    @GetMapping("/{id}")
    public PropertyView get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<PropertyView> create(@AuthenticationPrincipal UUID ownerId,
                                               @Valid @RequestBody PropertyRequest request) {
        PropertyView result = service.create(ownerId, request);
        log.info("Created property {}", result.id());
        return ResponseEntity.created(URI.create("/api/properties/" + result.id())).body(result);
    }

    @PutMapping("/{id}")
    public PropertyView update(@PathVariable UUID id, @AuthenticationPrincipal UUID ownerId,
                               @Valid @RequestBody PropertyRequest request) {
        PropertyView result = service.update(id, ownerId, request);
        log.info("Updated property {}", id);
        return result;
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, @AuthenticationPrincipal UUID ownerId) {
        service.delete(id, ownerId);
        log.info("Deleted property {}", id);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail concurrentChange() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The property changed during the request");
    }
}
