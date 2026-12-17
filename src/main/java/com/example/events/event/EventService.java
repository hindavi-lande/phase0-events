package com.example.events.event;

import com.example.events.common.ConflictException;
import com.example.events.common.FieldValidationException;
import com.example.events.common.InvalidQueryParameterException;
import com.example.events.common.ResourceNotFoundException;
import com.example.events.event.dto.EventRequest;
import com.example.events.event.dto.EventResponse;
import com.example.events.organizer.Organizer;
import com.example.events.organizer.OrganizerService;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EventService {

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
    public List<EventResponse> list(UUID organizerId, String status, String from, String to) {
        EventStatus parsedStatus = parseStatus(status);
        Instant fromInstant = parseInstant(from, "from");
        Instant toInstant = parseInstant(to, "to");

        if (fromInstant != null && toInstant != null && fromInstant.isAfter(toInstant)) {
            throw new InvalidQueryParameterException("from must not be after to");
        }

        List<Event> events = eventRepository.search(organizerId, parsedStatus, fromInstant, toInstant);
        return events.stream().map(EventResponse::from).toList();
    }

    private EventStatus parseStatus(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return EventStatus.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            throw new InvalidQueryParameterException("Invalid value for query parameter: status");
        }
    }

    private Instant parseInstant(String raw, String parameterName) {
        if (raw == null) {
            return null;
        }
        try {
            return Instant.parse(raw);
        } catch (DateTimeParseException ex) {
            try {
                return OffsetDateTime.parse(raw).toInstant();
            } catch (DateTimeParseException fallbackEx) {
                throw new InvalidQueryParameterException(
                        "Invalid value for query parameter: " + parameterName);
            }
        }
    }

    public EventResponse update(UUID id, EventRequest request) {
        Event event = findOrThrow(id);

        if (event.getStatus() == EventStatus.CANCELLED || event.getStatus() == EventStatus.COMPLETED) {
            throw new ConflictException("Event is immutable in status " + event.getStatus());
        }
        if (request.status() != event.getStatus()) {
            throw new ConflictException("Event status can only change through lifecycle endpoints");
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
            throw new ConflictException("Event cannot be deleted in status " + event.getStatus());
        }

        eventRepository.delete(event);
    }

    public EventResponse publish(UUID id) {
        Event event = findOrThrow(id);
        requireTransition(event, EventStatus.PUBLISHED);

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
        if (event.getTicketPrice() == null) {
            fieldErrors.put("ticketPrice", "ticketPrice is required");
        } else if (event.getTicketPrice().signum() < 0) {
            fieldErrors.put("ticketPrice", "ticketPrice must not be negative");
        }
        if (!fieldErrors.isEmpty()) {
            throw new FieldValidationException("Validation failed", fieldErrors);
        }

        Instant now = Instant.now();
        if (event.getStartsAt() == null
                || event.getStartsAt().isBefore(now.plus(Duration.ofHours(24)))) {
            throw new ConflictException(
                    "Event must start at least 24 hours in the future to be published");
        }

        event.setStatus(EventStatus.PUBLISHED);
        event.setPublishedAt(now);
        return EventResponse.from(eventRepository.save(event));
    }

    public EventResponse cancel(UUID id, String reason) {
        if (reason == null || reason.isBlank()) {
            Map<String, String> fieldErrors = new LinkedHashMap<>();
            fieldErrors.put("reason", "reason is required");
            throw new FieldValidationException("Validation failed", fieldErrors);
        }
        if (reason.length() > 200) {
            Map<String, String> fieldErrors = new LinkedHashMap<>();
            fieldErrors.put("reason", "reason must be at most 200 characters");
            throw new FieldValidationException("Validation failed", fieldErrors);
        }

        Event event = findOrThrow(id);
        requireTransition(event, EventStatus.CANCELLED);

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

        Instant now = Instant.now();
        if (event.getStartsAt() == null || !event.getStartsAt().isBefore(now)) {
            throw new ConflictException("Event has not started yet");
        }

        event.setStatus(EventStatus.COMPLETED);
        event.setCompletedAt(now);
        return EventResponse.from(eventRepository.save(event));
    }

    private void requireTransition(Event event, EventStatus target) {
        EventStatus current = event.getStatus();
        if (!isLegalTransition(current, target)) {
            throw new ConflictException(
                    "Event status cannot change from " + current + " to " + target);
        }
    }

    private boolean isLegalTransition(EventStatus current, EventStatus target) {
        if (current == null) {
            return false;
        }
        return switch (target) {
            case PUBLISHED -> current == EventStatus.DRAFT;
            case CANCELLED -> current == EventStatus.DRAFT
                    || current == EventStatus.PUBLISHED
                    || current == EventStatus.SOLD_OUT;
            case SOLD_OUT -> current == EventStatus.PUBLISHED;
            case COMPLETED -> current == EventStatus.PUBLISHED
                    || current == EventStatus.SOLD_OUT;
            default -> false;
        };
    }

    private Event findOrThrow(UUID id) {
        return eventRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + id));
    }
}
