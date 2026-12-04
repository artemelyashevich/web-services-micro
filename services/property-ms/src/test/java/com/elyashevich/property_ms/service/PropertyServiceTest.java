package com.elyashevich.property_ms.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.elyashevich.property_ms.dto.PropertyRequest;
import com.elyashevich.property_ms.dto.PropertySort;
import com.elyashevich.property_ms.dto.PropertyView;
import com.elyashevich.property_ms.model.Property;
import com.elyashevich.property_ms.repository.PropertyRepository;
import com.elyashevich.property_ms.repository.PropertySearch;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class PropertyServiceTest {

    private static final UUID PROPERTY_ID = UUID.randomUUID();
    private static final UUID OWNER_ID = UUID.randomUUID();

    private final PropertyRepository properties = mock(PropertyRepository.class);
    private final PropertyCache cache = mock(PropertyCache.class);
    private final PropertyService service = new PropertyService(properties, cache);

    @Test
    void rejectsAnonymousOwnedSearchBeforeQueryingTheDatabase() {
        assertThatThrownBy(() -> service.searchOwned(null, 0, 12))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
        verifyNoInteractions(properties);
    }

    @Test
    @SuppressWarnings("unchecked")
    void ownedSearchFiltersByAuthenticatedOwnerAndExcludesHiddenListings() {
        PageRequest page = PageRequest.of(2, 12, PropertySort.NEWEST.order());
        when(properties.findAll(any(Specification.class), eq(page))).thenReturn(Page.empty(page));

        var result = service.searchOwned(OWNER_ID, 2, 12);

        assertThat(result.page()).isEqualTo(2);
        assertThat(result.size()).isEqualTo(12);
        ArgumentCaptor<Specification<Property>> specification = ArgumentCaptor.forClass(Specification.class);
        verify(properties).findAll(specification.capture(), eq(page));
        Root<Property> root = mock(Root.class);
        CriteriaBuilder builder = mock(CriteriaBuilder.class);
        Path<Object> owner = mock(Path.class);
        Path<Object> deleted = mock(Path.class);
        Predicate activePredicate = mock(Predicate.class);
        Predicate ownerPredicate = mock(Predicate.class);
        when(root.get("ownerId")).thenReturn(owner);
        when(root.get("deletedAt")).thenReturn(deleted);
        when(builder.isNull(deleted)).thenReturn(activePredicate);
        when(builder.equal(owner, OWNER_ID)).thenReturn(ownerPredicate);

        specification.getValue().toPredicate(root, null, builder);

        verify(builder).isNull(deleted);
        verify(builder).equal(owner, OWNER_ID);
    }

    @Test
    void rejectsMutationBySomeoneOtherThanTheOwner() {
        PropertyRequest request = new PropertyRequest("Lake house", "Facing the lake", "Minsk", "Main St", 12000);
        Property property = new Property(OWNER_ID, request);
        when(properties.findByIdAndDeletedAtIsNull(PROPERTY_ID)).thenReturn(Optional.of(property));
        UUID visitorId = UUID.randomUUID();

        assertThatThrownBy(() -> service.update(PROPERTY_ID, visitorId, request))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> service.delete(PROPERTY_ID, visitorId))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThat(property.getDeletedAt()).isNull();
    }

    @Test
    void servesTheCachedViewForTheCurrentRevision() {
        when(properties.findActiveVersion(PROPERTY_ID)).thenReturn(Optional.of(2L));
        PropertyView view = new PropertyView(PROPERTY_ID, OWNER_ID, "Lake house", "Facing the lake",
            "Minsk", "Main St", 12000, Instant.EPOCH, Instant.EPOCH);
        when(cache.read(PROPERTY_ID, 2L)).thenReturn(Optional.of(view));

        assertThat(service.get(PROPERTY_ID)).isEqualTo(view);
        verify(properties).findActiveVersion(PROPERTY_ID);
        verifyNoMoreInteractions(properties);
        verify(cache).read(PROPERTY_ID, 2L);
    }

    @Test
    void deletionMakesCachedViewsUnreachable() {
        when(properties.findActiveVersion(PROPERTY_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(PROPERTY_ID))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verifyNoInteractions(cache);
    }

    @Test
    void rejectsInvertedPriceRangeBeforeQueryingTheDatabase() {
        PropertySearch search = new PropertySearch(null, null, 12000L, 10000L);

        assertThatThrownBy(() -> service.search(search, PropertySort.NEWEST, 0, 20))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(properties);
    }
}
