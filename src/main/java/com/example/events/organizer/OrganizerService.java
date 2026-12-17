package com.example.events.organizer;

import com.example.events.common.DuplicateResourceException;
import com.example.events.common.OrganizerHasEventsException;
import com.example.events.common.ResourceNotFoundException;
import com.example.events.event.Event;
import com.example.events.event.EventRepository;
import com.example.events.event.EventStatus;
import com.example.events.organizer.dto.OrganizerRequest;
import com.example.events.organizer.dto.OrganizerResponse;
import com.example.events.organizer.dto.OrganizerSummaryResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OrganizerService {

    private final OrganizerRepository organizerRepository;
    private final EventRepository eventRepository;

    public OrganizerService(
            OrganizerRepository organizerRepository,
            EventRepository eventRepository) {
        this.organizerRepository = organizerRepository;
        this.eventRepository = eventRepository;
    }

    public OrganizerResponse create(OrganizerRequest request) {
        if (organizerRepository.existsByEmailIgnoreCase(request.email())) {
            throw new DuplicateResourceException("Organizer email is already in use: " + request.email());
        }

        Organizer organizer = new Organizer(
                request.firstName(),
                request.lastName(),
                request.email(),
                request.phone(),
                request.organizationName(),
                request.status());

        return OrganizerResponse.from(organizerRepository.save(organizer));
    }

    @Transactional(readOnly = true)
    public OrganizerResponse getById(UUID id) {
        return OrganizerResponse.from(findOrThrow(id));
    }

    @Transactional(readOnly = true)
    public List<OrganizerResponse> list() {
        return organizerRepository.findAll().stream().map(OrganizerResponse::from).toList();
    }

    public OrganizerResponse update(UUID id, OrganizerRequest request) {
        Organizer organizer = findOrThrow(id);

        if (organizerRepository.existsByEmailIgnoreCaseAndIdNot(request.email(), id)) {
            throw new DuplicateResourceException("Organizer email is already in use: " + request.email());
        }

        organizer.setFirstName(request.firstName());
        organizer.setLastName(request.lastName());
        organizer.setEmail(request.email());
        organizer.setPhone(request.phone());
        organizer.setOrganizationName(request.organizationName());
        organizer.setStatus(request.status());

        return OrganizerResponse.from(organizerRepository.save(organizer));
    }

    @Transactional(readOnly = true)
    public OrganizerSummaryResponse summary(UUID id) {
        Organizer organizer = findOrThrow(id);
        List<Event> events = eventRepository.findAllByOrganizer_Id(id);

        Map<String, Long> statusCounts = new LinkedHashMap<>();
        for (EventStatus status : EventStatus.values()) {
            statusCounts.put(status.name(), 0L);
        }

        long totalCapacity = 0L;
        long upcomingEvents = 0L;
        BigDecimal totalTicketPrice = BigDecimal.ZERO;
        Instant nextEventAt = null;
        Instant now = Instant.now();

        for (Event event : events) {
            statusCounts.merge(event.getStatus().name(), 1L, Long::sum);
            totalCapacity += event.getCapacity();
            totalTicketPrice = totalTicketPrice.add(event.getTicketPrice());

            boolean upcomingStatus = event.getStatus() == EventStatus.PUBLISHED
                    || event.getStatus() == EventStatus.SOLD_OUT;
            if (upcomingStatus && event.getStartsAt().isAfter(now)) {
                upcomingEvents++;
                if (nextEventAt == null || event.getStartsAt().isBefore(nextEventAt)) {
                    nextEventAt = event.getStartsAt();
                }
            }
        }

        BigDecimal averageTicketPrice = events.isEmpty()
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : totalTicketPrice.divide(BigDecimal.valueOf(events.size()), 2, RoundingMode.HALF_UP);

        return new OrganizerSummaryResponse(
                organizer.getId(),
                organizer.getOrganizationName(),
                events.size(),
                statusCounts,
                totalCapacity,
                upcomingEvents,
                averageTicketPrice,
                nextEventAt);
    }

    public void delete(UUID id) {
        Organizer organizer = findOrThrow(id);

        if (eventRepository.existsByOrganizer_Id(id)) {
            throw new OrganizerHasEventsException(
                    "Organizer has events and cannot be deleted: " + id);
        }

        organizerRepository.delete(organizer);
    }

    /**
     * Resolves an organizer for another slice, so unknown ids surface as a 404 instead of an
     * opaque foreign-key failure.
     */
    @Transactional(readOnly = true)
    public Organizer findOrThrow(UUID id) {
        return organizerRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Organizer not found: " + id));
    }
}
