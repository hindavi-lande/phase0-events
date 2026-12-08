package com.example.events.event;

import java.util.Map;
import java.util.Set;

public enum EventStatus {
    DRAFT,
    PUBLISHED,
    SOLD_OUT,
    CANCELLED,
    COMPLETED;

    public static final Map<EventStatus, Set<EventStatus>> ALLOWED = Map.of(
            DRAFT, Set.of(PUBLISHED, CANCELLED),
            PUBLISHED, Set.of(SOLD_OUT, CANCELLED, COMPLETED),
            SOLD_OUT, Set.of(CANCELLED, COMPLETED),
            CANCELLED, Set.of(),
            COMPLETED, Set.of());

    public boolean canTransitionTo(EventStatus target) {
        return ALLOWED.getOrDefault(this, Set.of()).contains(target);
    }
}
