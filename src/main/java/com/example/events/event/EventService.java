package com.example.events.event;

import com.example.events.common.EventValidationException;
import com.example.events.common.InvalidEventStateException;
import com.example.events.common.ResourceNotFoundException;
import com.example.events.event.dto.EventRequest;
import com.example.events.event.dto.EventResponse;
import com.example.events.organizer.Organizer;
import com.example.events.organizer.OrganizerService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EventService {

    private static final Duration MINIMUM_PUBLISH_LEAD_TIME = Duration.ofHours(24);
    private static final int MAX_CANCELLATION_REASON_LENGTH = 200;

    private static final Map<EventStatus, Set<EventStatus>> ALLOWED_TRANSITIONS = Map.of(
            EventStatus.DRAFT,
            Set.of(EventStatus.PUBLISHED, EventStatus.CANCELLED),
            EventStatus.PUBLISHED,
            Set.of(EventStatus.SOLD_OUT, EventStatus.CANCELLED, EventStatus.COMPLETED),
            EventStatus.SOLD_OUT,
            Set.of(EventStatus.CANCELLED, EventStatus.COMPLETED),
            EventStatus.CANCELLED,
            Set.of(),
            EventStatus.COMPLETED,
            Set.of());

    private final EventRepository eventRepository;
    private final OrganizerService organizerService;

    public EventService(EventRepository eventRepository, OrganizerService organizerService) {
        this.eventRepository = eventRepository;
        this.organizerService = organizerService;
    }

    public EventResponse create(EventRequest request) {
        Organizer organizer = organizerService.findOrThrow(request.organizerId());

        Event event = new Event(
                organizer,
                request.title(),
                request.venue(),
                request.startsAt(),
                request.capacity(),
                request.ticketPrice(),
                request.status());

        return EventResponse.from(eventRepository.save(event));
    }

    @Transactional(readOnly = true)
    public EventResponse getById(UUID id) {
        return EventResponse.from(findOrThrow(id));
    }

    @Transactional(readOnly = true)
    public List<EventResponse> list(UUID organizerId) {
        List<Event> events = organizerId == null
                ? eventRepository.findAll()
                : eventRepository.findAllByOrganizer_Id(organizerId);

        return events.stream().map(EventResponse::from).toList();
    }

    public EventResponse update(UUID id, EventRequest request) {
        Event event = findOrThrow(id);
        EventStatus currentStatus = event.getStatus();

        if (currentStatus == EventStatus.CANCELLED || currentStatus == EventStatus.COMPLETED) {
            throw new InvalidEventStateException("Event is immutable in status " + currentStatus);
        }

        if (request.status() != currentStatus) {
            throw new InvalidEventStateException("Event status can only change through lifecycle endpoints");
        }

        Organizer organizer = organizerService.findOrThrow(request.organizerId());

        event.setOrganizer(organizer);
        event.setTitle(request.title());
        event.setVenue(request.venue());
        event.setStartsAt(request.startsAt());
        event.setCapacity(request.capacity());
        event.setTicketPrice(request.ticketPrice());

        return EventResponse.from(eventRepository.save(event));
    }

    public void delete(UUID id) {
        Event event = findOrThrow(id);

        if (event.getStatus() != EventStatus.DRAFT && event.getStatus() != EventStatus.CANCELLED) {
            throw new InvalidEventStateException("Event cannot be deleted in status " + event.getStatus());
        }

        eventRepository.delete(event);
    }

    public EventResponse publish(UUID id) {
        Event event = findOrThrow(id);
        assertTransition(event, EventStatus.PUBLISHED);
        requirePublishableFields(event);

        if (event.getStartsAt() == null
                || event.getStartsAt().isBefore(Instant.now().plus(MINIMUM_PUBLISH_LEAD_TIME))) {
            throw new InvalidEventStateException(
                    "Event must start at least 24 hours in the future to be published");
        }

        event.setStatus(EventStatus.PUBLISHED);
        event.setPublishedAt(Instant.now());

        return EventResponse.from(eventRepository.save(event));
    }

    public EventResponse cancel(UUID id, String reason) {
        Event event = findOrThrow(id);
        assertTransition(event, EventStatus.CANCELLED);

        if (reason == null || reason.isBlank()) {
            throw new EventValidationException("reason", "reason is required");
        }
        if (reason.length() > MAX_CANCELLATION_REASON_LENGTH) {
            throw new EventValidationException(
                    "reason", "reason must be at most 200 characters");
        }

        event.setStatus(EventStatus.CANCELLED);
        event.setCancelledAt(Instant.now());
        event.setCancellationReason(reason.trim());

        return EventResponse.from(eventRepository.save(event));
    }

    public EventResponse sellOut(UUID id) {
        Event event = findOrThrow(id);
        assertTransition(event, EventStatus.SOLD_OUT);

        event.setStatus(EventStatus.SOLD_OUT);
        event.setSoldOutAt(Instant.now());

        return EventResponse.from(eventRepository.save(event));
    }

    public EventResponse complete(UUID id) {
        Event event = findOrThrow(id);
        assertTransition(event, EventStatus.COMPLETED);

        if (event.getStartsAt() == null || !event.getStartsAt().isBefore(Instant.now())) {
            throw new InvalidEventStateException("Event has not started yet");
        }

        event.setStatus(EventStatus.COMPLETED);
        event.setCompletedAt(Instant.now());

        return EventResponse.from(eventRepository.save(event));
    }

    private void assertTransition(Event event, EventStatus target) {
        Set<EventStatus> allowed = ALLOWED_TRANSITIONS.getOrDefault(event.getStatus(), Set.of());

        if (!allowed.contains(target)) {
            throw new InvalidEventStateException(
                    "Event status cannot change from " + event.getStatus() + " to " + target);
        }
    }

    private void requirePublishableFields(Event event) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();

        if (event.getTitle() == null || event.getTitle().isBlank()) {
            fieldErrors.put("title", "title is required");
        }
        if (event.getVenue() == null || event.getVenue().isBlank()) {
            fieldErrors.put("venue", "venue is required");
        }
        if (event.getCapacity() < 1) {
            fieldErrors.put("capacity", "capacity must be at least 1");
        }
        BigDecimal ticketPrice = event.getTicketPrice();
        if (ticketPrice == null || ticketPrice.signum() < 0) {
            fieldErrors.put("ticketPrice", "ticketPrice must not be negative");
        }

        if (!fieldErrors.isEmpty()) {
            throw new EventValidationException(fieldErrors);
        }
    }

    private Event findOrThrow(UUID id) {
        return eventRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + id));
    }
}
