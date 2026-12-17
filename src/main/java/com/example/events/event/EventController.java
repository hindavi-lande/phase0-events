package com.example.events.event;

import com.example.events.event.dto.CancelEventRequest;
import com.example.events.event.dto.EventRequest;
import com.example.events.event.dto.EventResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/events")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @PostMapping
    public ResponseEntity<EventResponse> create(@Valid @RequestBody EventRequest request) {
        EventResponse created = eventService.create(request);
        return ResponseEntity.created(URI.create("/api/events/" + created.id())).body(created);
    }

    @GetMapping
    public List<EventResponse> list(
            @RequestParam(required = false) UUID organizerId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return eventService.list(organizerId, status, from, to);
    }

    @GetMapping("/{id}")
    public EventResponse get(@PathVariable UUID id) {
        return eventService.getById(id);
    }

    @PutMapping("/{id}")
    public EventResponse update(@PathVariable UUID id, @Valid @RequestBody EventRequest request) {
        return eventService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        eventService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/publish")
    public EventResponse publish(@PathVariable UUID id) {
        return eventService.publish(id);
    }

    @PostMapping("/{id}/cancel")
    public EventResponse cancel(
            @PathVariable UUID id,
            @RequestBody(required = false) CancelEventRequest request) {
        return eventService.cancel(id, request == null ? null : request.reason());
    }

    @PostMapping("/{id}/sell-out")
    public EventResponse sellOut(@PathVariable UUID id) {
        return eventService.sellOut(id);
    }

    @PostMapping("/{id}/complete")
    public EventResponse complete(@PathVariable UUID id) {
        return eventService.complete(id);
    }
}
