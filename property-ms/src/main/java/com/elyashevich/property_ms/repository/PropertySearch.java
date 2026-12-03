package com.elyashevich.property_ms.repository;

import com.elyashevich.property_ms.model.Property;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

public record PropertySearch(String q, String city, Long minPriceCents, Long maxPriceCents) {

    public Specification<Property> specification() {
        return (root, query, cb) -> {
            List<Predicate> filters = new ArrayList<>();
            filters.add(cb.isNull(root.get("deletedAt")));

            if (StringUtils.hasText(q)) {
                String pattern = "%" + escapeLike(normalize(q)) + "%";
                filters.add(cb.or(
                    cb.like(cb.lower(root.get("title")), pattern, '!'),
                    cb.like(cb.lower(root.get("description")), pattern, '!'),
                    cb.like(cb.lower(root.get("address")), pattern, '!')
                ));
            }
            if (StringUtils.hasText(city)) {
                filters.add(cb.equal(cb.lower(root.get("city")), normalize(city)));
            }
            if (minPriceCents != null) {
                filters.add(cb.ge(root.get("dailyPriceCents"), minPriceCents));
            }
            if (maxPriceCents != null) {
                filters.add(cb.le(root.get("dailyPriceCents"), maxPriceCents));
            }
            return cb.and(filters.toArray(Predicate[]::new));
        };
    }

    private static String normalize(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }

    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
