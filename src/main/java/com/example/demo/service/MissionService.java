package com.example.demo.service;

import com.example.demo.dto.*;
import com.example.demo.entity.*;
import com.example.demo.enums.EventType;
import com.example.demo.enums.MissionType;
import com.example.demo.exception.NotFoundException;
import com.example.demo.producer.EventProducer;
import com.example.demo.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Slf4j
@Service
public class MissionService {

    private static final int REWARD_POINTS = 777;

    private final UserRepository userRepository;
    private final LoginRecordRepository loginRecordRepository;
    private final GameRepository gameRepository;
    private final GameLaunchRecordRepository gameLaunchRecordRepository;
    private final GamesPlayRecordRepository gamesPlayRecordRepository;
    private final MissionRepository missionRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final EventProducer eventProducer;

    public MissionService(UserRepository userRepository,
                          LoginRecordRepository loginRecordRepository,
                          GameRepository gameRepository,
                          GameLaunchRecordRepository gameLaunchRecordRepository,
                          GamesPlayRecordRepository gamesPlayRecordRepository,
                          MissionRepository missionRepository,
                          ProcessedEventRepository processedEventRepository,
                          EventProducer eventProducer) {
        this.userRepository = userRepository;
        this.loginRecordRepository = loginRecordRepository;
        this.gameRepository = gameRepository;
        this.gameLaunchRecordRepository = gameLaunchRecordRepository;
        this.gamesPlayRecordRepository = gamesPlayRecordRepository;
        this.missionRepository = missionRepository;
        this.processedEventRepository = processedEventRepository;
        this.eventProducer = eventProducer;
    }

    // ── Login ─────────────────────────────────────────────────────────────────

    @CacheEvict(value = "missions", key = "#username")
    @Transactional
    public void handleLogin(String username, LocalDate loginDate) {
        User user = findOrCreateUser(username);
        initMissionsIfAbsent(user.getId());

        // loginDate is only supplied by tests to simulate consecutive days; otherwise today.
        LocalDate date = (loginDate != null) ? loginDate : LocalDate.now();
        if (!loginRecordRepository.existsByUserIdAndLoginDate(user.getId(), date)) {
            loginRecordRepository.save(new LoginRecord(user.getId(), date));
        }

        int streak = calculateLoginStreak(user.getId());
        updateMission(user.getId(), MissionType.LOGIN_3_DAYS, Math.min(streak, 3));
        checkAndGrantReward(user);
    }

    // ── LaunchGame ────────────────────────────────────────────────────────────

    @CacheEvict(value = "missions", key = "#username")
    @Transactional
    public void handleLaunchGame(String username, Long gameId) {
        User user = getUser(username);
        gameRepository.findById(gameId)
                .orElseThrow(() -> new NotFoundException("Game not found: " + gameId));

        if (!gameLaunchRecordRepository.existsByUserIdAndGameId(user.getId(), gameId)) {
            gameLaunchRecordRepository.save(new GameLaunchRecord(user.getId(), gameId));
        }

        long distinctGames = gameLaunchRecordRepository.countDistinctGamesByUserId(user.getId());
        updateMission(user.getId(), MissionType.LAUNCH_3_GAMES, (int) Math.min(distinctGames, 3));
        checkAndGrantReward(user);
    }

    // ── Play (send MQ, consumer does the heavy lifting) ──────────────────────

    @Transactional
    public void handlePlay(String username, Long gameId, int score) {
        User user = getUser(username);
        gameRepository.findById(gameId)
                .orElseThrow(() -> new NotFoundException("Game not found: " + gameId));

        eventProducer.sendPlayEvent(MissionEvent.of(EventType.PLAY, username, user.getId(), gameId, score));
    }

    // ── Get missions (cached) ─────────────────────────────────────────────────

    @Cacheable(value = "missions", key = "#username")
    @Transactional(readOnly = true)
    public MissionCenterResponse getMissions(String username) {
        User user = getUser(username);

        List<MissionView> missions = missionRepository.findByUserId(user.getId())
                .stream()
                .map(MissionView::from)
                .toList();

        return new MissionCenterResponse(username, missions, user.isRewardGranted(), user.getRewardPoints());
    }


    // ── Get games (cached) ─────────────────────────────────────────────────

    // single read + cached, so no service-level transaction needed
    @Cacheable(value = "games")
    public GameResponse getGames() {
        List<GameView> games = gameRepository.findAll().stream().map(GameView::from).toList();
        return new GameResponse(games);
    }


    // ── Shared: called by consumer after processing a PLAY event ─────────────

    @CacheEvict(value = "missions", key = "#event.username()")
    @Transactional
    public void handlePlayEvent(MissionEvent event) {
        // Idempotency: RocketMQ is at-least-once, so a redelivered event must not double-count.
        // The marker is written in this same transaction as the work, so they commit together.
        if (processedEventRepository.existsById(event.eventId())) {
            log.info("Skipping duplicate PLAY event {}", event.eventId());
            return;
        }

        Long userId = event.userId();
        // Lock the user row first: play events are consumed by multiple threads,
        // so this serializes processing per user and keeps the session count accurate.
        User user = userRepository.findByIdForUpdate(userId).orElseThrow();

        gamesPlayRecordRepository.save(new GamesPlayRecord(userId, event.gameId(), event.score()));

        long sessions = gamesPlayRecordRepository.countByUserId(userId);
        int totalScore = gamesPlayRecordRepository.sumScoreByUserId(userId);

        // Both conditions must hold: >= 3 sessions AND total score > 1000
        int progress = (sessions >= 3 && totalScore > 1000) ? 3 : (int) Math.min(sessions, 2);
        updateMission(userId, MissionType.PLAY_3_SESSIONS_1000, progress);

        checkAndGrantReward(user);

        processedEventRepository.save(new ProcessedEvent(event.eventId()));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    // Only login bootstraps a user; gameplay endpoints require an existing one.
    private User findOrCreateUser(String username) {
        return userRepository.findByUsername(username)
                .orElseGet(() -> {
                    User created = userRepository.save(new User(username));
                    log.info("Created new user '{}' (id={})", username, created.getId());
                    return created;
                });
    }

    private User getUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("User not found: " + username));
    }

    private void initMissionsIfAbsent(Long userId) {
        record MissionDef(MissionType type, int target) {
        }
        List<MissionDef> defs = List.of(
                new MissionDef(MissionType.LOGIN_3_DAYS, 3),
                new MissionDef(MissionType.LAUNCH_3_GAMES, 3),
                new MissionDef(MissionType.PLAY_3_SESSIONS_1000, 3));

        for (MissionDef def : defs) {
            missionRepository.findByUserIdAndMissionType(userId, def.type())
                    .orElseGet(() -> missionRepository.save(new Mission(userId, def.type(), def.target())));
        }
    }

    private void updateMission(Long userId, MissionType type, int newProgress) {
        missionRepository.findByUserIdAndMissionType(userId, type)
                .ifPresent(m -> {
                    boolean wasCompleted = m.isCompleted();
                    m.updateProgress(newProgress);
                    missionRepository.save(m);
                    if (!wasCompleted && m.isCompleted()) {
                        log.info("Mission {} completed for userId={}", type, userId);
                    }
                });
    }

    private void checkAndGrantReward(User user) {
        if (user.isRewardGranted()) return;

        List<Mission> missions = missionRepository.findByUserId(user.getId());
        boolean allCompleted = missions.size() == 3
                && missions.stream().allMatch(Mission::isCompleted);

        if (allCompleted) {
            user.grantReward(REWARD_POINTS);
            userRepository.save(user);
            log.info("All missions completed for userId={}, granted {} reward points",
                    user.getId(), REWARD_POINTS);
        }
    }

    private int calculateLoginStreak(Long userId) {
        List<LocalDate> dates = loginRecordRepository
                .findByUserIdOrderByLoginDateDesc(userId)
                .stream()
                .map(LoginRecord::getLoginDate)
                .toList();

        if (dates.isEmpty()) {
            return 0;
        }

        // Count the consecutive run ending at the most recent login. This mission is a one-time
        // achievement (3 consecutive days within the 30-day window), not a live "current" streak,
        // so we anchor on the latest login rather than requiring it to be today.
        int streak = 1;
        for (int i = 1; i < dates.size(); i++) {
            if (dates.get(i - 1).minusDays(1).equals(dates.get(i))) {
                streak++;
            } else {
                break;
            }
        }
        return streak;
    }
}
