package com.elyashevich.property_ms.model;

import com.elyashevich.property_ms.dto.PropertyRequest;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Getter
@Entity
@Table(name = "properties")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Property {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID ownerId;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(nullable = false, length = 4000)
    private String description;

    @Column(nullable = false, length = 120)
    private String city;

    @Column(nullable = false)
    private String address;

    @Column(nullable = false)
    private long dailyPriceCents;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    private Instant deletedAt;

    @Version
    @Column(nullable = false)
    private long version;

    public Property(UUID ownerId, PropertyRequest request) {
        this.ownerId = ownerId;
        update(request);
    }

    public void update(PropertyRequest request) {
        title = request.title().strip();
        description = request.description().strip();
        city = request.city().strip();
        address = request.address().strip();
        dailyPriceCents = request.dailyPriceCents();
    }

    public void delete() {
        deletedAt = Instant.now();
    }
}
