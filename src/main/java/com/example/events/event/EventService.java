package com.example.events.event;

import com.example.events.common.InvalidQueryParameterException;
import com.example.events.common.ResourceNotFoundException;
import com.example.events.event.dto.EventRequest;
import com.example.events.event.dto.EventResponse;
import com.example.events.organizer.Organizer;
import com.example.events.organizer.OrganizerService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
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
    public List<EventResponse> list(
            UUID organizerId, EventStatus status, Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidQueryParameterException("from must not be after to");
        }

        Specification<Event> specification =
                EventSpecifications.combine(organizerId, status, from, to);
        Sort sort = Sort.by(Sort.Direction.ASC, "startsAt")
                .and(Sort.by(Sort.Direction.ASC, "id"));

        return eventRepository.findAll(specification, sort).stream()
                .map(EventResponse::from)
                .toList();
    }

    public EventResponse update(UUID id, EventRequest request) {
        Event event = findOrThrow(id);
        Organizer organizer = organizerService.findOrThrow(request.organizerId());

        event.setOrganizer(organizer);
        event.setTitle(request.title());
        event.setVenue(request.venue());
        event.setStartsAt(request.startsAt());
        event.setCapacity(request.capacity());
        event.setTicketPrice(request.ticketPrice());
        event.setStatus(request.status());

        return EventResponse.from(eventRepository.save(event));
    }

    public void delete(UUID id) {
        eventRepository.delete(findOrThrow(id));
    }

    private Event findOrThrow(UUID id) {
        return eventRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + id));
    }
}
