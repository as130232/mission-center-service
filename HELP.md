# HELP — Setup & Verification Guide

Mission Center Service: a 30-day new-user mission system built with **Spring Boot 3.5.3 / Java 21**,
**MySQL**, **Redis** and **RocketMQ**.

- Three missions: (1) log in 3 consecutive days, (2) launch ≥3 different games,
  (3) play ≥3 sessions with a combined score > 1,000.
- Completing all three grants a **777-point** reward.

---

## 1. Prerequisites

- Docker + Docker Compose
- JDK 21+ (the project ships a Maven wrapper `./mvnw`, no local Maven needed)

---

## 2. Start the infrastructure

```bash
docker compose up -d --wait   # blocks until every service is healthy — including the
                              # RocketMQ broker registering with the namesrv
```

`--wait` holds until the healthchecks pass, so by the time it returns the whole stack is
ready. This is what prevents the app from starting against a not-yet-ready cluster (which
otherwise fails with `send request to <...9876> failed` on a fresh/cold start).

| Service | Port / URL |
|---------|------------|
| MySQL   | 3306 (db `taskdb`, user `taskuser` / `taskpass`) |
| Redis   | 6379 |
| RocketMQ Namesrv | 9876 |
| RocketMQ Broker  | 10911 |
| RocketMQ Console  | http://localhost:8088 |

The schema in `init.sql` is applied automatically on first container start (it also seeds 5 games).
The RocketMQ broker takes ~20–30s to register with the namesrv on a cold start; `--wait` above
already blocks for that, so the stack is ready to serve `/play` as soon as the command returns.

> If the DB container already existed and the schema is missing, re-apply it with:
> `docker exec -i mysql mysql -utaskuser -ptaskpass taskdb < init.sql`

---

## 3. Run the application

```bash
./mvnw spring-boot:run
```

The service starts on **http://localhost:8080**. Connection settings live in
`src/main/resources/application.yaml`.

**Swagger UI** (interactive API docs): **http://localhost:8080/swagger-ui.html**
(OpenAPI spec at `/v3/api-docs`).

---

## 4. API reference

| Method | Path | Body | Notes |
|--------|------|------|-------|
| POST | `/login` | `{"username":"alice"}` | Creates the user if new; records a login. Optional `"date"` (see §6). |
| POST | `/launchGame` | `{"username":"alice","gameId":1}` | User must already exist (else 404). Deduplicated per game. |
| POST | `/play` | `{"username":"alice","gameId":1,"score":400}` | Async via RocketMQ; returns **202 Accepted**. |
| GET | `/missions?username=alice` | — | Mission progress + reward status (cached in Redis). |
| GET | `/games` | — | List available games (cached in Redis). |

**Error responses** (JSON `{"status":..., "message":...}`): `400` validation error,
`404` user/game not found, `500` unexpected.

Only `/login` creates users; gameplay endpoints assume an existing (logged-in) user.

---

## 5. Full walkthrough — complete all missions and earn 777

Assuming today is `2026-08-19` (adjust the two past dates accordingly):

```bash
# Mission 1: log in 3 consecutive days (see §6 for how the date param works)
curl -X POST localhost:8080/login -H 'Content-Type: application/json' -d '{"username":"alice","date":"2026-08-17"}'
curl -X POST localhost:8080/login -H 'Content-Type: application/json' -d '{"username":"alice","date":"2026-08-18"}'
curl -X POST localhost:8080/login -H 'Content-Type: application/json' -d '{"username":"alice"}'

# Mission 2: launch 3 different games
curl -X POST localhost:8080/launchGame -H 'Content-Type: application/json' -d '{"username":"alice","gameId":1}'
curl -X POST localhost:8080/launchGame -H 'Content-Type: application/json' -d '{"username":"alice","gameId":2}'
curl -X POST localhost:8080/launchGame -H 'Content-Type: application/json' -d '{"username":"alice","gameId":3}'

# Mission 3: play 3 sessions with a combined score > 1000
curl -X POST localhost:8080/play -H 'Content-Type: application/json' -d '{"username":"alice","gameId":1,"score":400}'
curl -X POST localhost:8080/play -H 'Content-Type: application/json' -d '{"username":"alice","gameId":2,"score":400}'
curl -X POST localhost:8080/play -H 'Content-Type: application/json' -d '{"username":"alice","gameId":3,"score":400}'

# Check progress (play is async — wait 1-2s). All three COMPLETED, rewardPoints = 777.
# NOTE: on a brand-new environment the very first /play batch can take ~20-30s to be reflected,
# because the topic is auto-created on first send and the consumer must rebalance onto it.
# Re-run this after a moment; subsequent events are near-instant.
curl 'localhost:8080/missions?username=alice'
```

Expected final response:

```json
{
  "username": "alice",
  "missions": [
    {"missionType": "LOGIN_3_DAYS", "progress": 3, "target": 3, "status": "COMPLETED"},
    {"missionType": "LAUNCH_3_GAMES", "progress": 3, "target": 3, "status": "COMPLETED"},
    {"missionType": "PLAY_3_SESSIONS_1000", "progress": 3, "target": 3, "status": "COMPLETED"}
  ],
  "rewardGranted": true,
  "rewardPoints": 777
}
```

---

## 6. Testing the "3 consecutive days" mission

You obviously can't wait 3 real days, so `/login` accepts an **optional `date`** field
(ISO `yyyy-MM-dd`) used only for testing. The login-streak is anchored on **today**, so the
last login must be today (omit `date`):

```
POST /login {"username":"alice","date":"<two days ago>"}
POST /login {"username":"alice","date":"<yesterday>"}
POST /login {"username":"alice"}                       # today
```

In production this field would be removed or gated behind a test profile.

---

## 7. Running the tests

```bash
./mvnw test
```

Unit + web-layer tests cover the core business logic: login-streak calculation, distinct-game
counting, the play double-condition (≥3 sessions **and** total score > 1000), reward idempotency,
not-found handling, and the REST endpoints (status codes + validation).

A coverage report (JaCoCo) is generated at `target/site/jacoco/index.html`.

---

## 8. Redis cache (Spring Cache abstraction)

`GET /missions` and `GET /games` are cached in Redis via Spring's cache abstraction
(`@Cacheable`), with a 60s TTL and JSON serialization (see `RedisConfig`). Any write that
changes a user's progress evicts that user's entry via `@CacheEvict`, so reads never go stale.
Static game data relies on the TTL instead of eviction.

You can watch it work:

```bash
curl 'localhost:8080/missions?username=alice'     # cache miss -> queries DB, then caches
docker exec redis redis-cli KEYS '*'              # -> missions::alice , games::SimpleKey []
docker exec redis redis-cli TTL missions::alice   # -> ~60 (seconds remaining)

curl -X POST localhost:8080/login -H 'Content-Type: application/json' -d '{"username":"alice"}'
docker exec redis redis-cli KEYS 'missions*'      # entry evicted by the login write
```

A second `GET /missions` within the TTL is served straight from Redis without touching MySQL.

---

## 9. RocketMQ notes & troubleshooting

- Message flow: `/play` → producer sends to topic `mission-events` (tag `PLAY`) →
  `PlayEventConsumer` persists the record, recalculates progress, and grants the reward.
- Inspect messages in the console at **http://localhost:8088**.
- **`No route info of this topic: mission-events`** on `/play`: the broker hasn't registered
  with the namesrv yet, or advertises an unreachable address. `broker.conf` sets
  `brokerIP1 = 127.0.0.1` and `autoCreateTopicEnable = true` so the topic auto-creates once the
  broker is up. Check registration with:

  ```bash
  docker exec rocketmq-broker sh mqadmin clusterList -n rocketmq-namesrv:9876   # expect a broker-a row
  ```

  On a fresh cold start the broker occasionally stalls and never registers (a known RocketMQ
  quirk on Apple-Silicon/emulated Docker). The broker's healthcheck catches this — `docker
  compose up -d --wait` will time out instead of returning, and `docker compose ps` shows the
  broker as `unhealthy` rather than `healthy`. When that happens, restart it and re-wait:

  ```bash
  docker compose restart rocketmq-broker
  docker compose up -d --wait                 # returns once broker-a is registered
  ```

---

## 10. Reset local state

```bash
docker compose down -v          # stops containers and removes volumes (wipes DB + MQ data)
docker compose up -d --wait     # fresh start; init.sql re-applied, blocks until the stack is ready
```
