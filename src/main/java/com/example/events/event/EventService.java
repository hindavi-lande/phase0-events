package com.example.events.event;

import com.example.events.common.EventConflictException;
import com.example.events.common.EventValidationException;
import com.example.events.common.ResourceNotFoundException;
import com.example.events.event.dto.CancelEventRequest;
import com.example.events.event.dto.EventRequest;
import com.example.events.event.dto.EventResponse;
import com.example.events.organizer.Organizer;
import com.example.events.organizer.OrganizerService;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EventService {

    private static final Duration PUBLISH_LEAD_TIME = Duration.ofHours(24);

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

        if (event.getStatus() == EventStatus.CANCELLED || event.getStatus() == EventStatus.COMPLETED) {
            throw new EventConflictException("Event is immutable in status " + event.getStatus());
        }
        if (request.status() != event.getStatus()) {
            throw new EventConflictException("Event status can only change through lifecycle endpoints");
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
            throw new EventConflictException("Event cannot be deleted in status " + event.getStatus());
        }

        eventRepository.delete(event);
    }

    public EventResponse publish(UUID id) {
        Event event = findOrThrow(id);
        assertTransitionAllowed(event, EventStatus.PUBLISHED);

        Map<String, String> fieldErrors = new LinkedHashMap<>();
        if (event.getTitle() == null || event.getTitle().isBlank()) {
            fieldErrors.put("title", "title is required");
        }
        if (event.getVenue() == null || event.getVenue().isBlank()) {
            fieldErrors.put("venue", "venue is required");
        }
        if (event.getCapacity() <= 0) {
            fieldErrors.put("capacity", "capacity must be at least 1");
        }
        if (event.getTicketPrice() == null || event.getTicketPrice().signum() < 0) {
            fieldErrors.put("ticketPrice", "ticketPrice must not be negative");
        }
        if (!fieldErrors.isEmpty()) {
            throw new EventValidationException(fieldErrors);
        }

        if (event.getStartsAt() == null
                || event.getStartsAt().isBefore(Instant.now().plus(PUBLISH_LEAD_TIME))) {
            throw new EventConflictException(
                    "Event must start at least 24 hours in the future to be published");
        }

        event.setStatus(EventStatus.PUBLISHED);
        event.setPublishedAt(Instant.now());

        return EventResponse.from(eventRepository.save(event));
    }

    public EventResponse cancel(UUID id, CancelEventRequest request) {
        Event event = findOrThrow(id);
        assertTransitionAllowed(event, EventStatus.CANCELLED);

        event.setStatus(EventStatus.CANCELLED);
        event.setCancelledAt(Instant.now());
        event.setCancellationReason(request.reason());

        return EventResponse.from(eventRepository.save(event));
    }

    public EventResponse sellOut(UUID id) {
        Event event = findOrThrow(id);
        assertTransitionAllowed(event, EventStatus.SOLD_OUT);

        event.setStatus(EventStatus.SOLD_OUT);
        event.setSoldOutAt(Instant.now());

        return EventResponse.from(eventRepository.save(event));
    }

    public EventResponse complete(UUID id) {
        Event event = findOrThrow(id);
        assertTransitionAllowed(event, EventStatus.COMPLETED);

        if (event.getStartsAt() == null || !event.getStartsAt().isBefore(Instant.now())) {
            throw new EventConflictException("Event has not started yet");
        }

        event.setStatus(EventStatus.COMPLETED);
        event.setCompletedAt(Instant.now());

        return EventResponse.from(eventRepository.save(event));
    }

    private void assertTransitionAllowed(Event event, EventStatus target) {
        EventStatus current = event.getStatus();
        if (!isTransitionAllowed(current, target)) {
            throw new EventConflictException(
                    "Event status cannot change from " + current + " to " + target);
        }
    }

    private boolean isTransitionAllowed(EventStatus current, EventStatus target) {
        return switch (current) {
            case DRAFT -> target == EventStatus.PUBLISHED || target == EventStatus.CANCELLED;
            case PUBLISHED -> target == EventStatus.SOLD_OUT
                    || target == EventStatus.CANCELLED
                    || target == EventStatus.COMPLETED;
            case SOLD_OUT -> target == EventStatus.CANCELLED || target == EventStatus.COMPLETED;
            case CANCELLED, COMPLETED -> false;
        };
    }

    private Event findOrThrow(UUID id) {
        return eventRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + id));
    }
}
