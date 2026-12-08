package com.example.events.event;

import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Composable filters for the read-only event listing. Every filter is optional; a null value
 * contributes no predicate, so an empty set of arguments matches every event.
 */
public final class EventSpecifications {

    private EventSpecifications() {
    }

    public static Specification<Event> combine(
            UUID organizerId, EventStatus status, Instant from, Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (organizerId != null) {
                predicates.add(cb.equal(root.get("organizer").get("id"), organizerId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("startsAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("startsAt"), to));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
