package com.example.events.event;

public enum EventStatus {
    DRAFT,
    PUBLISHED,
    SOLD_OUT,
    CANCELLED,
    COMPLETED;

    public boolean canTransitionTo(EventStatus target) {
        if (target == null) {
            return false;
        }

        return switch (this) {
            case DRAFT -> target == PUBLISHED || target == CANCELLED;
            case PUBLISHED -> target == SOLD_OUT || target == CANCELLED || target == COMPLETED;
            case SOLD_OUT -> target == CANCELLED || target == COMPLETED;
            case CANCELLED, COMPLETED -> false;
        };
    }

    public boolean isTerminal() {
        return this == CANCELLED || this == COMPLETED;
    }
}
