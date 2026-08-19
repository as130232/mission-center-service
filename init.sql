CREATE TABLE IF NOT EXISTS users (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    username    VARCHAR(100) NOT NULL,
    reward_points INT NOT NULL DEFAULT 0,
    reward_granted BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_username (username)
);

CREATE TABLE IF NOT EXISTS games (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    name       VARCHAR(100) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- login_record: one row per user per calendar day (unique ensures idempotency)
CREATE TABLE IF NOT EXISTS login_record (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT NOT NULL,
    login_date DATE NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_date (user_id, login_date)
);

-- game_launch_record: tracks distinct games launched per user
CREATE TABLE IF NOT EXISTS game_launch_record (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT NOT NULL,
    game_id     BIGINT NOT NULL,
    launched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_user (user_id)
);

CREATE TABLE IF NOT EXISTS games_play_record (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT NOT NULL,
    game_id    BIGINT NOT NULL,
    score      INT NOT NULL DEFAULT 0,
    played_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_user (user_id)
);

-- missions: one row per (user, mission_type), status: IN_PROGRESS | COMPLETED
CREATE TABLE IF NOT EXISTS missions (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id      BIGINT NOT NULL,
    mission_type VARCHAR(40) NOT NULL,
    progress     INT NOT NULL DEFAULT 0,
    target       INT NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',
    completed_at DATETIME,
    updated_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_mission (user_id, mission_type)
);

-- processed_event: idempotency markers for consumed MQ events (at-least-once dedup)
CREATE TABLE IF NOT EXISTS processed_event (
    event_id     VARCHAR(36) PRIMARY KEY,
    processed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- seed a few games so clients don't have to pre-create them
INSERT IGNORE INTO games (id, name) VALUES
    (1, 'Golden Dragon Slots'),
    (2, 'Live Baccarat VIP'),
    (3, 'European Roulette 3D'),
    (4, 'Fish Hunters'),
    (5, 'Texas Poker');
