# Meetings & Scheduling Service

Standalone Spring Boot service for managing meetings and meeting attendees. It owns its own
datasource and has no build, compile-time, or runtime dependency on the core `phase0-events`
service or its `Client`, `Campaign`, `Lead`, and `Member` classes.

## Build and run

The module is self-contained and is not wired into the root Maven build.

```bash
# Run the full test suite
mvn -f meetings-scheduling-service/pom.xml clean test

# Package the service
mvn -f meetings-scheduling-service/pom.xml -DskipTests package

# Run on port 8086
mvn -f meetings-scheduling-service/pom.xml spring-boot:run
```

From inside the module directory the equivalent commands are `mvn clean test`,
`mvn -DskipTests package`, and `mvn spring-boot:run`.

## Configuration

- Default port: `8086` (`server.port=8086`)
- Default datasource: `jdbc:h2:mem:meetings;DB_CLOSE_DELAY=-1;MODE=PostgreSQL`
- Test profile (`test`) datasource: `jdbc:h2:mem:meetings-test;DB_CLOSE_DELAY=-1;MODE=PostgreSQL`
  with `ddl-auto=create-drop`
- H2 console: `/h2-console`

## REST endpoints

### Meetings

| Method | Path | Behaviour |
| --- | --- | --- |
| POST | `/api/meetings` | Create a meeting, returns `201` and `Location` header |
| GET | `/api/meetings` | List all meetings |
| GET | `/api/meetings/{id}` | Get a meeting by id, `404` when absent |
| PUT | `/api/meetings/{id}` | Full replace of a meeting, `404` when absent |
| DELETE | `/api/meetings/{id}` | Delete a meeting, returns `204` |

Meeting fields: `leadId`, `memberId`, `clientId` (plain UUID references, non-null, never checked
against another service), `scheduledAt` (required Instant), `durationMinutes` (required, minimum 1),
`status` (`SCHEDULED`, `COMPLETED`, `CANCELLED`, `NO_SHOW`), and optional `notes`.

### Attendees

| Method | Path | Behaviour |
| --- | --- | --- |
| POST | `/api/attendees` | Create an attendee, returns `201` and `Location` header |
| GET | `/api/attendees` | List all attendees; optional `meetingId` query parameter filters by meeting |
| GET | `/api/attendees/{id}` | Get an attendee by id, `404` when absent |
| PUT | `/api/attendees/{id}` | Full replace of an attendee, `404` when absent |
| DELETE | `/api/attendees/{id}` | Delete an attendee, returns `204` |

Attendee fields: `meetingId` (required, must reference a meeting in this service, otherwise `404`),
`attendeeType` (`MEMBER`, `CLIENT_REP`), `name` (required), `email` (required, valid email), and
`responseStatus` (optional, defaults to `PENDING`; also supports `ACCEPTED`, `DECLINED`).

## Schema notes

- `Meeting` stores `lead_id`, `member_id`, and `client_id` as plain UUID columns with no foreign key
  or JPA relation to any core service entity.
- `Attendee` has a real `@ManyToOne` relation to `Meeting` through `meeting_id`, mapped with
  `@OnDelete(action = OnDeleteAction.CASCADE)`.
- Enums are stored as strings.

## Cascade delete behaviour

Deleting a meeting deletes all of its attendees. `MeetingService.delete` loads the meeting,
calls `AttendeeRepository.deleteAllByMeetingId(id)` first, and then deletes the meeting. The
database-level `ON DELETE CASCADE` on `attendees.meeting_id` provides a second layer of safety.
The integration test `MeetingCascadeDeleteIntegrationTest` verifies this end to end: deleting a
meeting with attendees makes subsequent attendee `GET` requests return `404` and leaves the
attendee table empty.

## Error responses

Errors use the shared `ApiError` shape: `timestamp`, `status`, `error`, `message`, and
`fieldErrors`. `ResourceNotFoundException` maps to `404`, bean validation failures map to `400`
with `fieldErrors`, malformed JSON (including invalid enum values) maps to `400`, and
`DataIntegrityViolationException` maps to `409`.
