# Design & Architecture — Mission Center Service

A 30-day new-user mission system. Users trigger actions (login / launchGame / play) through REST
APIs; the system tracks progress on three missions and grants a one-time **777-point** reward when
all three complete.

---

## 1. High-level architecture

```
                       ┌──────────────────────────────────────────────┐
   HTTP client ───────▶│  MissionController  (REST, validation)        │
                       └───────┬───────────────────────┬──────────────┘
                               │ login / launchGame     │ play
                               ▼ (synchronous)           ▼ (async)
                       ┌──────────────────┐      ┌──────────────────┐
                       │  MissionService  │      │  EventProducer    │
                       │  (business logic)│      │  RocketMQTemplate │
                       └───────┬──────────┘      └────────┬─────────┘
                               │                          │ topic: mission-events (tag PLAY)
              ┌────────────────┼───────────┐              ▼
              ▼                ▼            ▼      ┌──────────────────┐
        ┌──────────┐   ┌────────────┐  ┌───────┐ │ PlayEventConsumer │
        │  MySQL   │   │   Redis    │  │  ...  │ │ (@RocketMQListener)│
        │ (JPA)    │   │(Spring Cache)│ └───────┘ └────────┬─────────┘
        └──────────┘   └────────────┘                      │ calls back into
                                                           ▼  MissionService.handlePlayEvent
```

**Layering:** `controller / service / repository / entity / dto / enums / producer / consumer /
config / exception`. The controller is thin (validation + status codes); all business rules live in
`MissionService`.

---

## 2. Why event-driven only for `/play`

`login` and `launchGame` are single, well-bounded operations, so they update progress
**synchronously**. `play` needs cross-session aggregation (session count + score sum) and is the
highest-frequency action in a real gaming product, so it is **published to RocketMQ and returns
`202 Accepted`**; a consumer does the heavier work off the request path.

**Trade-off — eventual consistency:** after `POST /play`, an immediate `GET /missions` may briefly
not reflect the new event (the consumer processes within ~1s). This is the deliberate cost of
decoupling. A strong-consistency variant would persist synchronously and use MQ only to recompute.

---

## 3. Data model

| Table | Purpose |
|-------|---------|
| `users` | user + `reward_points`, `reward_granted` (reward idempotency flag) |
| `games` | game metadata (seeded) |
| `login_record` | one row per user per day — `UNIQUE(user_id, login_date)` dedups same-day logins |
| `game_launch_record` | launches; distinct `game_id` count drives the launch mission |
| `games_play_record` | play sessions (`score`); count + sum drive the play mission |
| `missions` | per-user mission progress — `UNIQUE(user_id, mission_type)` |

## 4. Mission rules

- **LOGIN_3_DAYS**: insert login (deduped by unique key) → compute the trailing streak **ending
  today** → `progress = min(streak, 3)`.
- **LAUNCH_3_GAMES**: `COUNT(DISTINCT game_id)` → `progress = min(distinct, 3)`.
- **PLAY_3_SESSIONS_1000**: `COUNT(*)` sessions and `SUM(score)`; complete only when
  **sessions ≥ 3 AND total score > 1000**.
- **Reward**: when all three missions are COMPLETED and `reward_granted = false`, grant 777 and set
  the flag — idempotent, so replays/extra events never double-grant.

## 5. Concurrency

Play events are consumed by multiple threads. Without care, concurrent transactions each see only
their own inserted row under MySQL's REPEATABLE READ snapshot, undercounting the aggregate
(a lost-update). `handlePlayEvent` takes a **pessimistic lock on the user row**
(`SELECT ... FOR UPDATE`) so a user's play events are processed serially and the count stays
correct. The lock also serializes reward granting.

## 6. Caching (Redis via Spring Cache)

`GET /missions` and `GET /games` use `@Cacheable` (Redis backend, 60s TTL, JSON serialization).
Writes evict the affected user via `@CacheEvict`. Dynamic data (missions) uses eviction; near-static
data (games) relies on TTL.

---

## 7. Scaling the play path for a high-frequency product

The current implementation (synchronous DB insert + `COUNT/SUM` + row lock, per event) is correct
and simple, which is the right call at this scale — the play mission caps at 3 sessions, and the
API is already shielded by MQ. But for a genuinely high-throughput scenario (e.g. a *fish-hunter*
game emitting many score events per second per user), I would evolve the consumer as follows:

1. **Replace the row lock with a Redis atomic counter.** `HINCRBY user:{id}:play_stats sessions/score`
   is atomic, so it removes the per-user serialization bottleneck without a DB lock — this is the
   key point: Redis *replaces* the lock rather than sitting on top of it.
2. **Keep raw events off the hot path.** Persist `games_play_record` in **async batches** (the MQ
   buffer already absorbs the API burst); the DB remains the durable system of record.
3. **Idempotency.** Carry an event id and dedup (e.g. `SETNX processed:{eventId}`) so RocketMQ's
   at-least-once redelivery can't double-count.
4. **Durability / reconciliation.** Seed the Redis counter from the DB on cold start / cache miss,
   and fall back to `COUNT/SUM` if Redis is unavailable, so a Redis flush can't corrupt progress.

I deliberately did **not** build this for the assignment: a half-implemented distributed counter
(non-transactional increments mixed into a DB transaction, no idempotency, no reconciliation) is
worse than a clean synchronous version. The lesson is matching complexity to the actual requirement.

## 8. Known trade-offs / limitations

- **At-least-once MQ delivery**: handled. Each play event carries a UUID `eventId`; the consumer
  records it in `processed_event` (unique key) within the same transaction as the work and skips
  already-processed events, so a redelivery can't double-count or double-reward.
- **Eventual consistency** on the play path (§2).
- **`brokerIP1 = 127.0.0.1`** in `broker.conf` lets a host-run app reach the dockerized broker; it
  assumes the app runs on the host (see HELP.md §3), not inside the compose network.
- **Login `date` parameter** is a test-only aid to simulate consecutive days; it would be removed or
  gated behind a test profile in production.

## 9. Testing

- **Unit tests** (`MissionServiceTest`, Mockito): streak calculation, distinct-game counting, the
  play double-condition, reward idempotency, not-found handling.
- **Web-layer tests** (`MissionControllerTest`, `@WebMvcTest` + MockMvc): endpoint status codes
  (200/202/400/404) and validation.
- Coverage report via JaCoCo at `target/site/jacoco/index.html`.
