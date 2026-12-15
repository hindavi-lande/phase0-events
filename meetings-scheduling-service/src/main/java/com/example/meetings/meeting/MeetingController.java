package com.example.meetings.meeting;

import com.example.meetings.meeting.dto.MeetingRequest;
import com.example.meetings.meeting.dto.MeetingResponse;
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
@RequestMapping("/api/meetings")
public class MeetingController {

    private final MeetingService meetingService;

    public MeetingController(MeetingService meetingService) {
        this.meetingService = meetingService;
    }

    @PostMapping
    public ResponseEntity<MeetingResponse> create(@Valid @RequestBody MeetingRequest request) {
        MeetingResponse created = meetingService.create(request);
        return ResponseEntity.created(URI.create("/api/meetings/" + created.id())).body(created);
    }

    @GetMapping
    public List<MeetingResponse> list() {
        return meetingService.list();
    }

    @GetMapping("/{id}")
    public MeetingResponse get(@PathVariable UUID id) {
        return meetingService.getById(id);
    }

    @PutMapping("/{id}")
    public MeetingResponse update(@PathVariable UUID id, @Valid @RequestBody MeetingRequest request) {
        return meetingService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        meetingService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
