# phase0-events

Phase 0 scaffold: two entities, plain CRUD, one foreign-key relation. No auth, no
capacity reservations, no ticketing, no schedules — deliberately.

## Stack

| | |
|---|---|
| Java | 21 (toolchain target) |
| Spring Boot | 3.5.6 |
| Persistence | Spring Data JPA + Hibernate |
| Database | H2 in-memory (`MODE=PostgreSQL`) |
| Build | Maven |

## Run

```bash
mvn spring-boot:run          # http://localhost:8085
mvn test                     # integration tests
mvn clean package            # executable jar in target/
```

H2 console: <http://localhost:8085/h2-console> (JDBC URL `jdbc:h2:mem:events`, user `sa`, empty password).

## Domain

```
Organizer 1 ──── * Event
```

**Organizer** — `id`, `firstName`, `lastName`, `email` (unique), `phone`,
`organizationName` (1–120 chars), `status` (`ACTIVE` | `INACTIVE`)

**Event** — `id`, `organizerId` (FK → Organizer, required),
`title` (1–200 chars), `venue` (1–200 chars), `startsAt` (future),
`capacity` (1–100000), `ticketPrice` (non-negative, 2 dp),
`status` (`DRAFT` | `PUBLISHED` | `SOLD_OUT` | `CANCELLED` | `COMPLETED`),
`createdAt`

The FK is mapped as a lazy `@ManyToOne` on `Event`; the wire format exposes it
as a flat `organizerId` so responses never leak the entity graph.

## API

Both resources expose the same five operations, and organizers add a portfolio summary.

| Method | Path | Success |
|---|---|---|
| `POST` | `/api/{organizers,events}` | `201` + `Location` |
| `GET` | `/api/{organizers,events}/{id}` | `200` |
| `GET` | `/api/{organizers,events}` | `200` (unpaged list) |
| `PUT` | `/api/{organizers,events}/{id}` | `200` (full replace) |
| `DELETE` | `/api/{organizers,events}/{id}` | `204` |
| `GET` | `/api/organizers/{id}/summary` | `200` (portfolio aggregate) |

`GET /api/events` accepts four optional query parameters. All are optional and may be
combined; omitting every parameter returns every event.

| Parameter | Meaning |
|---|---|
| `organizerId` | UUID of the organizer |
| `status` | one of `DRAFT`, `PUBLISHED`, `SOLD_OUT`, `CANCELLED`, `COMPLETED` |
| `from` | ISO-8601 instant; keeps events with `startsAt >= from` (inclusive) |
| `to` | ISO-8601 instant; keeps events with `startsAt <= to` (inclusive) |

Results are always ordered by `startsAt` ascending, then by `id` ascending, so repeated
calls return a stable order. A filter combination with no matches returns `200` with `[]`.
An invalid value, or `from` later than `to`, returns `400` on the shared error shape.

`GET /api/organizers/{id}/summary` returns a one-call portfolio view for an organizer:

```json
{
  "organizerId": "7f3c...",
  "organizationName": "Analytical Engines Ltd",
  "totalEvents": 4,
  "statusCounts": { "DRAFT": 1, "PUBLISHED": 2, "SOLD_OUT": 1, "CANCELLED": 0, "COMPLETED": 0 },
  "totalCapacity": 1300,
  "upcomingEvents": 3,
  "averageTicketPrice": 86.25,
  "nextEventAt": "2027-04-10T18:00:00Z"
}
```

`statusCounts` always contains every status key in enum order. `totalCapacity` is the sum of
`capacity` over the organizer's events. `upcomingEvents` counts only `PUBLISHED` and
`SOLD_OUT` events with `startsAt` strictly after now, and `nextEventAt` is the earliest such
`startsAt` (or `null`). `averageTicketPrice` is the mean `ticketPrice` rounded to 2 decimals
`HALF_UP`, or `0.00` when the organizer has no events.

### Example

```bash
ORGANIZER=$(curl -s -X POST localhost:8085/api/organizers \
  -H 'Content-Type: application/json' \
  -d '{"firstName":"Ada","lastName":"Lovelace","email":"ada@example.com","phone":"+44 20 7946 0958","organizationName":"Analytical Engines Ltd","status":"ACTIVE"}')

ID=$(echo "$ORGANIZER" | sed -n 's/.*"id":"\([^"]*\)".*/\1/p')

curl -s -X POST localhost:8085/api/events \
  -H 'Content-Type: application/json' \
  -d "{\"organizerId\":\"$ID\",\"title\":\"Spring Tech Conference\",\"venue\":\"Grand Hall, London\",\"startsAt\":\"2027-05-20T09:00:00Z\",\"capacity\":500,\"ticketPrice\":99.00,\"status\":\"DRAFT\"}"
```

## Errors

Every handled failure returns the same body, so clients parse one shape:

```json
{
  "timestamp": "2026-12-01T09:15:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "fieldErrors": { "email": "email must be a valid address" }
}
```

| Status | Cause |
|---|---|
| `400` | bean-validation failure (`fieldErrors` populated), malformed JSON / unknown enum value, invalid query parameter value (`organizerId`, `status`, `from`, `to`), or `from` later than `to` |
| `404` | unknown id — including an `Event` pointing at a non-existent `Organizer` |
| `409` | duplicate `email`, or deleting an `Organizer` that still has events |

## Layout

```
com.example.events
├── EventsApplication.java
├── common/              ApiError, GlobalExceptionHandler, 4 exception types
├── organizer/           entity, enum, repository, service, controller, dto/
└── event/               entity, enum, repository, service, controller, dto/
```

Each slice is self-contained; `EventService` resolves the FK through
`OrganizerService.findOrThrow`, which is the single place the `Organizer` 404 is raised.

## Tests

Integration tests run against real H2 with `MockMvc`:

- `EventsApplicationTests` — context loads with both slices wired
- `OrganizerControllerIntegrationTest` — full CRUD, duplicate email, validation, delete guard
- `OrganizerSummaryIntegrationTest` — aggregate counts, capacity, upcoming window, HALF_UP average
- `EventControllerIntegrationTest` — full CRUD, organizer FK, filtering, ordering, validation
