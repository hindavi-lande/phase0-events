package com.example.events.event;

import com.example.events.common.EventLifecycleException;
import com.example.events.common.FieldValidationException;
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

    private static final int MAX_CANCELLATION_REASON_LENGTH = 200;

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

    public EventResponse publish(UUID id) {
        Event event = findOrThrow(id);
        requireTransition(event, EventStatus.PUBLISHED);

        Instant now = Instant.now();
        if (event.getStartsAt() == null
                || event.getStartsAt().isBefore(now.plus(Duration.ofHours(24)))) {
            throw new EventLifecycleException(
                    "Event must start at least 24 hours in the future to be published");
        }

        ensurePublishableFields(event);

        event.setStatus(EventStatus.PUBLISHED);
        event.setPublishedAt(now);

        return EventResponse.from(eventRepository.save(event));
    }

    public EventResponse cancel(UUID id, CancelEventRequest request) {
        Event event = findOrThrow(id);
        requireTransition(event, EventStatus.CANCELLED);

        String reason = request == null ? null : request.reason();
        Map<String, String> fieldErrors = new LinkedHashMap<>();

        if (reason == null || reason.isBlank()) {
            fieldErrors.put("reason", "reason is required");
        } else if (reason.length() > MAX_CANCELLATION_REASON_LENGTH) {
            fieldErrors.put("reason", "reason must be at most 200 characters");
        }

        if (!fieldErrors.isEmpty()) {
            throw new FieldValidationException("Validation failed", fieldErrors);
        }

        event.setStatus(EventStatus.CANCELLED);
        event.setCancelledAt(Instant.now());
        event.setCancellationReason(reason);

        return EventResponse.from(eventRepository.save(event));
    }

    public EventResponse sellOut(UUID id) {
        Event event = findOrThrow(id);
        requireTransition(event, EventStatus.SOLD_OUT);

        event.setStatus(EventStatus.SOLD_OUT);
        event.setSoldOutAt(Instant.now());

        return EventResponse.from(eventRepository.save(event));
    }

    public EventResponse complete(UUID id) {
        Event event = findOrThrow(id);
        requireTransition(event, EventStatus.COMPLETED);

        if (event.getStartsAt() == null || !event.getStartsAt().isBefore(Instant.now())) {
            throw new EventLifecycleException("Event has not started yet");
        }

        event.setStatus(EventStatus.COMPLETED);
        event.setCompletedAt(Instant.now());

        return EventResponse.from(eventRepository.save(event));
    }

    public EventResponse update(UUID id, EventRequest request) {
        Event event = findOrThrow(id);
        EventStatus storedStatus = event.getStatus();

        if (storedStatus == EventStatus.CANCELLED || storedStatus == EventStatus.COMPLETED) {
            throw new EventLifecycleException("Event is immutable in status " + storedStatus);
        }

        if (request.status() != storedStatus) {
            throw new EventLifecycleException(
                    "Event status can only change through lifecycle endpoints");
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
        EventStatus status = event.getStatus();

        if (status != EventStatus.DRAFT && status != EventStatus.CANCELLED) {
            throw new EventLifecycleException("Event cannot be deleted in status " + status);
        }

        eventRepository.delete(event);
    }

    private void requireTransition(Event event, EventStatus target) {
        EventStatus current = event.getStatus();

        if (!current.canTransitionTo(target)) {
            throw new EventLifecycleException(
                    "Event status cannot change from " + current + " to " + target);
        }
    }

    private void ensurePublishableFields(Event event) {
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
            throw new FieldValidationException("Validation failed", fieldErrors);
        }
    }

    private Event findOrThrow(UUID id) {
        return eventRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + id));
    }
}
