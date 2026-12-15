package com.example.meetings.attendee;

import com.example.meetings.attendee.dto.AttendeeRequest;
import com.example.meetings.attendee.dto.AttendeeResponse;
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
@RequestMapping("/api/attendees")
public class AttendeeController {

    private final AttendeeService attendeeService;

    public AttendeeController(AttendeeService attendeeService) {
        this.attendeeService = attendeeService;
    }

    @PostMapping
    public ResponseEntity<AttendeeResponse> create(@Valid @RequestBody AttendeeRequest request) {
        AttendeeResponse created = attendeeService.create(request);
        return ResponseEntity.created(URI.create("/api/attendees/" + created.id())).body(created);
    }

    @GetMapping
    public List<AttendeeResponse> list(@RequestParam(required = false) UUID meetingId) {
        return attendeeService.list(meetingId);
    }

    @GetMapping("/{id}")
    public AttendeeResponse get(@PathVariable UUID id) {
        return attendeeService.getById(id);
    }

    @PutMapping("/{id}")
    public AttendeeResponse update(@PathVariable UUID id, @Valid @RequestBody AttendeeRequest request) {
        return attendeeService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        attendeeService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
