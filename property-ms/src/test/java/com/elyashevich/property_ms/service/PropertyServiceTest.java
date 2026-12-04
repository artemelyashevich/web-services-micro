package com.elyashevich.property_ms.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class PropertyServiceTest {

    private static final UUID PROPERTY_ID = UUID.randomUUID();
    private static final UUID OWNER_ID = UUID.randomUUID();

    private final PropertyRepository properties = mock(PropertyRepository.class);
    private final PropertyCache cache = mock(PropertyCache.class);
    private final PropertyService service = new PropertyService(properties, cache);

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
