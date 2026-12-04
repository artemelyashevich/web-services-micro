package com.elyashevich.property_ms.service;

import com.elyashevich.property_ms.dto.PropertyPage;
import com.elyashevich.property_ms.dto.PropertyRequest;
import com.elyashevich.property_ms.dto.PropertySort;
import com.elyashevich.property_ms.dto.PropertyView;
import com.elyashevich.property_ms.model.Property;
import com.elyashevich.property_ms.repository.PropertyRepository;
import com.elyashevich.property_ms.repository.PropertySearch;
import com.elyashevich.utills.audit.AuditContext;
import com.elyashevich.utills.audit.LogAudit;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class PropertyService {

    private final PropertyRepository properties;
    private final PropertyCache cache;

    @Transactional(readOnly = true)
    public PropertyPage search(PropertySearch search, PropertySort sort, int page, int size) {
        if (search.minPriceCents() != null && search.maxPriceCents() != null
            && search.minPriceCents() > search.maxPriceCents()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Minimum price exceeds maximum price");
        }
        return PropertyPage.from(properties.findAll(search.specification(), PageRequest.of(page, size, sort.order())));
    }

    /** Returns one page of the caller's active listings without scanning the public catalog. */
    @Transactional(readOnly = true)
    public PropertyPage searchOwned(UUID ownerId, int page, int size) {
        if (ownerId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        var active = new PropertySearch(null, null, null, null).specification();
        var owned = active.and((root, query, cb) -> cb.equal(root.get("ownerId"), ownerId));
        return PropertyPage.from(properties.findAll(owned, PageRequest.of(page, size, PropertySort.NEWEST.order())));
    }

    public PropertyView get(UUID id) {
        // Read the active revision first so concurrent mutations cannot repopulate the current cache key with old data.
        long version = properties.findActiveVersion(id).orElseThrow(this::notFound);
        return cache.read(id, version).orElseGet(() -> {
            Property property = activeProperty(id);
            PropertyView view = PropertyView.from(property);
            cache.write(view, property.getVersion());
            return view;
        });
    }

    public Optional<Property> findActive(UUID id) {
        return properties.findByIdAndDeletedAtIsNull(id);
    }

    @Transactional
    @LogAudit("PROPERTY_CREATED")
    public PropertyView create(UUID ownerId, PropertyRequest request) {
        Property property = properties.saveAndFlush(new Property(ownerId, request));
        AuditContext.targetId(property.getId().toString());
        return PropertyView.from(property);
    }

    @Transactional
    @LogAudit("PROPERTY_UPDATED")
    public PropertyView update(UUID id, UUID ownerId, PropertyRequest request) {
        AuditContext.targetId(id.toString());
        Property property = ownedProperty(id, ownerId);
        property.update(request);
        return PropertyView.from(properties.saveAndFlush(property));
    }

    @Transactional
    @LogAudit("PROPERTY_DELETED")
    public void delete(UUID id, UUID ownerId) {
        AuditContext.targetId(id.toString());
        ownedProperty(id, ownerId).delete();
    }

    private Property activeProperty(UUID id) {
        return findActive(id).orElseThrow(this::notFound);
    }

    private Property ownedProperty(UUID id, UUID ownerId) {
        Property property = activeProperty(id);
        if (!property.getOwnerId().equals(ownerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the owner can change this property");
        }
        return property;
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Property not found");
    }
}
