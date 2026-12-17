package com.example.events.organizer;

import com.example.events.organizer.dto.OrganizerRequest;
import com.example.events.organizer.dto.OrganizerResponse;
import com.example.events.organizer.dto.OrganizerSummaryResponse;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/organizers")
public class OrganizerController {

    private final OrganizerService organizerService;

    public OrganizerController(OrganizerService organizerService) {
        this.organizerService = organizerService;
    }

    @PostMapping
    public ResponseEntity<OrganizerResponse> create(@Valid @RequestBody OrganizerRequest request) {
        OrganizerResponse created = organizerService.create(request);
        return ResponseEntity.created(URI.create("/api/organizers/" + created.id())).body(created);
    }

    @GetMapping
    public List<OrganizerResponse> list() {
        return organizerService.list();
    }

    @GetMapping("/{id}")
    public OrganizerResponse get(@PathVariable UUID id) {
        return organizerService.getById(id);
    }

    @GetMapping("/{id}/summary")
    public OrganizerSummaryResponse summary(@PathVariable UUID id) {
        return organizerService.summary(id);
    }

    @PutMapping("/{id}")
    public OrganizerResponse update(@PathVariable UUID id, @Valid @RequestBody OrganizerRequest request) {
        return organizerService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        organizerService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
