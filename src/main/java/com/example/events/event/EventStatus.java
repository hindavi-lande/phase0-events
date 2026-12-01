package com.example.events.event;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public enum EventStatus {
    DRAFT,
    PUBLISHED,
    SOLD_OUT,
    CANCELLED,
    COMPLETED;

    private static final Map<EventStatus, Set<EventStatus>> ALLOWED_TRANSITIONS;

    static {
        Map<EventStatus, Set<EventStatus>> transitions = new EnumMap<>(EventStatus.class);
        transitions.put(DRAFT, EnumSet.of(PUBLISHED, CANCELLED));
        transitions.put(PUBLISHED, EnumSet.of(SOLD_OUT, CANCELLED, COMPLETED));
        transitions.put(SOLD_OUT, EnumSet.of(CANCELLED, COMPLETED));
        transitions.put(CANCELLED, EnumSet.noneOf(EventStatus.class));
        transitions.put(COMPLETED, EnumSet.noneOf(EventStatus.class));
        ALLOWED_TRANSITIONS = Collections.unmodifiableMap(transitions);
    }

    /**
     * Single source of truth for the status lifecycle. A source status may only move to the
     * statuses listed here; CANCELLED and COMPLETED allow no outgoing transition.
     */
    public boolean canTransitionTo(EventStatus target) {
        return ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(target);
    }

    public boolean hasLegallyAllowedTarget(EventStatus target) {
        return canTransitionTo(target);
    }

    public boolean isTerminal() {
        return this == CANCELLED || this == COMPLETED;
    }
}
