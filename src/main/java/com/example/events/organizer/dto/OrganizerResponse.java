package com.example.events.organizer.dto;

import com.example.events.organizer.Organizer;
import com.example.events.organizer.OrganizerStatus;
import java.util.UUID;

public record OrganizerResponse(
        UUID id,
        String firstName,
        String lastName,
        String email,
        String phone,
        String organizationName,
        OrganizerStatus status) {

    public static OrganizerResponse from(Organizer organizer) {
        return new OrganizerResponse(
                organizer.getId(),
                organizer.getFirstName(),
                organizer.getLastName(),
                organizer.getEmail(),
                organizer.getPhone(),
                organizer.getOrganizationName(),
                organizer.getStatus());
    }
}
