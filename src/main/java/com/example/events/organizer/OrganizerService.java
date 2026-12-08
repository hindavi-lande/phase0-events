package com.example.events.organizer;

import com.example.events.common.DuplicateResourceException;
import com.example.events.common.OrganizerHasEventsException;
import com.example.events.common.ResourceNotFoundException;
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

    public void delete(UUID id) {
        Organizer organizer = findOrThrow(id);

        if (eventRepository.existsByOrganizer_Id(id)) {
            throw new OrganizerHasEventsException(
                    "Organizer has events and cannot be deleted: " + id);
        }

        organizerRepository.delete(organizer);
    }

    @Transactional(readOnly = true)
    public OrganizerSummaryResponse summary(UUID id) {
        Organizer organizer = findOrThrow(id);
        Instant now = Instant.now();

        Map<EventStatus, Long> statusCounts = new LinkedHashMap<>();
        for (EventStatus status : EventStatus.values()) {
            statusCounts.put(status, 0L);
        }

        long totalEvents = 0L;
        long totalCapacity = 0L;
        BigDecimal priceSum = BigDecimal.ZERO;

        for (Object[] row : eventRepository.summarizeByStatus(id)) {
            EventStatus status = EventStatus.valueOf(row[0].toString());
            long count = ((Number) row[1]).longValue();
            long capacity = row[2] == null ? 0L : ((Number) row[2]).longValue();
            BigDecimal price = row[3] == null
                    ? BigDecimal.ZERO
                    : new BigDecimal(row[3].toString());

            statusCounts.put(status, count);
            totalEvents += count;
            totalCapacity += capacity;
            priceSum = priceSum.add(price);
        }

        BigDecimal averageTicketPrice = totalEvents == 0L
                ? new BigDecimal("0.00")
                : priceSum.divide(BigDecimal.valueOf(totalEvents), 2, RoundingMode.HALF_UP);

        long upcomingEvents = 0L;
        Instant nextEventAt = null;
        List<Object[]> upcomingRows = eventRepository.summarizeUpcoming(
                id, List.of(EventStatus.PUBLISHED, EventStatus.SOLD_OUT), now);
        if (!upcomingRows.isEmpty()) {
            Object[] upcoming = upcomingRows.get(0);
            upcomingEvents = ((Number) upcoming[0]).longValue();
            nextEventAt = toInstant(upcoming[1]);
        }

        return new OrganizerSummaryResponse(
                organizer.getId(),
                organizer.getOrganizationName(),
                totalEvents,
                statusCounts,
                totalCapacity,
                upcomingEvents,
                averageTicketPrice,
                nextEventAt);
    }

    private static Instant toInstant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toInstant();
        }
        if (value instanceof java.time.OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant();
        }
        if (value instanceof java.time.LocalDateTime localDateTime) {
            return localDateTime.toInstant(java.time.ZoneOffset.UTC);
        }
        throw new IllegalArgumentException("Unsupported instant value: " + value.getClass());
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
