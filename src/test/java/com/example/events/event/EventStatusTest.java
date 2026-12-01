package com.example.events.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class EventStatusTest {

    private static final Set<String> LEGAL_TRANSITIONS = Set.of(
            "DRAFT->PUBLISHED",
            "DRAFT->CANCELLED",
            "PUBLISHED->SOLD_OUT",
            "PUBLISHED->CANCELLED",
            "PUBLISHED->COMPLETED",
            "SOLD_OUT->CANCELLED",
            "SOLD_OUT->COMPLETED");

    @Test
    void everySourceTargetPairFollowsTheTransitionWhitelist() {
        int checked = 0;

        for (EventStatus source : EventStatus.values()) {
            for (EventStatus target : EventStatus.values()) {
                checked++;

                boolean expected = LEGAL_TRANSITIONS.contains(source + "->" + target);

                assertThat(source.canTransitionTo(target))
                        .as("%s -> %s", source, target)
                        .isEqualTo(expected);
                assertThat(source.hasLegallyAllowedTarget(target))
                        .as("%s -> %s (alias)", source, target)
                        .isEqualTo(expected);
            }
        }

        assertThat(checked).isEqualTo(25);
    }

    @Test
    void exactlySevenTransitionsAreLegal() {
        int legal = 0;

        for (EventStatus source : EventStatus.values()) {
            for (EventStatus target : EventStatus.values()) {
                if (source.canTransitionTo(target)) {
                    legal++;
                }
            }
        }

        assertThat(legal).isEqualTo(7);
    }

    @Test
    void terminalStatusesAllowNoOutgoingTransition() {
        assertThat(EventStatus.CANCELLED.isTerminal()).isTrue();
        assertThat(EventStatus.COMPLETED.isTerminal()).isTrue();
        assertThat(EventStatus.DRAFT.isTerminal()).isFalse();
        assertThat(EventStatus.PUBLISHED.isTerminal()).isFalse();
        assertThat(EventStatus.SOLD_OUT.isTerminal()).isFalse();

        for (EventStatus target : EventStatus.values()) {
            assertThat(EventStatus.CANCELLED.canTransitionTo(target)).isFalse();
            assertThat(EventStatus.COMPLETED.canTransitionTo(target)).isFalse();
        }
    }
}
