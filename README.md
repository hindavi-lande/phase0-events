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
`createdAt`, plus nullable lifecycle audit fields `publishedAt`, `soldOutAt`,
`completedAt`, `cancelledAt` and `cancellationReason` (1–200 chars when present)

The FK is mapped as a lazy `@ManyToOne` on `Event`; the wire format exposes it
as a flat `organizerId` so responses never leak the entity graph.

## API

Both resources expose the same five operations.

| Method | Path | Success |
|---|---|---|
| `POST` | `/api/{organizers,events}` | `201` + `Location` |
| `GET` | `/api/{organizers,events}/{id}` | `200` |
| `GET` | `/api/{organizers,events}` | `200` (unpaged list) |
| `PUT` | `/api/{organizers,events}/{id}` | `200` (full replace) |
| `DELETE` | `/api/{organizers,events}/{id}` | `204` |

`GET /api/events?organizerId={id}` filters by organizer.

### Event lifecycle

Status is never written through `PUT /api/events/{id}`. Instead, status changes
go through explicit lifecycle endpoints, each returning the updated event:

| Method | Path | Request body | Success |
|---|---|---|---|
| `POST` | `/api/events/{id}/publish` | none | `200`, `status: PUBLISHED`, `publishedAt` set |
| `POST` | `/api/events/{id}/cancel` | `{"reason":"..."}` | `200`, `status: CANCELLED`, `cancelledAt` and `cancellationReason` set |
| `POST` | `/api/events/{id}/sell-out` | none | `200`, `status: SOLD_OUT`, `soldOutAt` set |
| `POST` | `/api/events/{id}/complete` | none | `200`, `status: COMPLETED`, `completedAt` set |

Legal transitions:

```
DRAFT      -> PUBLISHED, CANCELLED
PUBLISHED  -> SOLD_OUT, CANCELLED, COMPLETED
SOLD_OUT   -> CANCELLED, COMPLETED
CANCELLED  -> (terminal)
COMPLETED  -> (terminal)
```

Additional rules:

- `publish` requires `startsAt` to be at least 24 hours in the future and a
  complete event (non-blank title and venue, positive capacity, non-negative
  ticket price).
- `cancel` requires `reason` with 1–200 characters.
- `complete` requires `startsAt` to be in the past.
- `PUT` cannot change `status`; `CANCELLED` and `COMPLETED` events cannot be
  edited at all.
- `DELETE` is allowed only for `DRAFT` and `CANCELLED` events.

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
| `400` | bean-validation failure (`fieldErrors` populated), or malformed JSON / unknown enum value |
| `404` | unknown id — including an `Event` pointing at a non-existent `Organizer` |
| `409` | duplicate `email`; deleting an `Organizer` that still has events; an illegal event status transition (`Event status cannot change from {current} to {target}`); publishing less than 24 hours ahead (`Event must start at least 24 hours in the future to be published`); completing an event that has not started (`Event has not started yet`); changing status through `PUT` (`Event status can only change through lifecycle endpoints`); editing a terminal event (`Event is immutable in status {status}`); deleting a non-deletable event (`Event cannot be deleted in status {status}`) |

Publishing an incomplete event returns `400` with `fieldErrors` naming the
offending field. Cancelling without a usable reason returns `400` with
`fieldErrors.reason` set to `reason is required`, and a reason over 200
characters returns `400` with `fieldErrors.reason` set to
`reason must be at most 200 characters`.

## Layout

```
com.example.events
├── EventsApplication.java
├── common/              ApiError, GlobalExceptionHandler, 5 exception types
├── organizer/           entity, enum, repository, service, controller, dto/
└── event/               entity, enum, repository, service, controller, dto/
```

Each slice is self-contained; `EventService` resolves the FK through
`OrganizerService.findOrThrow`, which is the single place the `Organizer` 404 is raised.

## Tests

Integration tests run against real H2 with `MockMvc`:

- `EventsApplicationTests` — context loads with both slices wired
- `OrganizerControllerIntegrationTest` — full CRUD, duplicate email, validation, delete guard
- `EventControllerIntegrationTest` — full CRUD, organizer FK, filtering, validation, update/delete guards
- `EventLifecycleIntegrationTest` — legal transition matrix, audit timestamps, publish/complete guards, reason validation, unknown ids
