package com.example.demo;

import com.example.demo.dto.MissionEvent;
import com.example.demo.entity.*;
import com.example.demo.enums.EventType;
import com.example.demo.enums.MissionType;
import com.example.demo.exception.NotFoundException;
import com.example.demo.producer.EventProducer;
import com.example.demo.repository.*;
import com.example.demo.service.MissionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MissionServiceTest {

    @Mock UserRepository userRepository;
    @Mock LoginRecordRepository loginRecordRepository;
    @Mock GameRepository gameRepository;
    @Mock GameLaunchRecordRepository gameLaunchRecordRepository;
    @Mock GamesPlayRecordRepository gamesPlayRecordRepository;
    @Mock MissionRepository missionRepository;
    @Mock ProcessedEventRepository processedEventRepository;
    @Mock EventProducer eventProducer;

    @InjectMocks MissionService missionService;

    private static final Long USER_ID = 1L;
    private static final String USERNAME = "alice";

    private User user;
    private Mission loginMission;
    private Mission launchMission;
    private Mission playMission;

    @BeforeEach
    void setUp() {
        user = new User(USERNAME);
        ReflectionTestUtils.setField(user, "id", USER_ID);

        loginMission  = new Mission(USER_ID, MissionType.LOGIN_3_DAYS, 3);
        launchMission = new Mission(USER_ID, MissionType.LAUNCH_3_GAMES, 3);
        playMission   = new Mission(USER_ID, MissionType.PLAY_3_SESSIONS_1000, 3);

        when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.of(user));
        when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(missionRepository.findByUserIdAndMissionType(USER_ID, MissionType.LOGIN_3_DAYS))
                .thenReturn(Optional.of(loginMission));
        when(missionRepository.findByUserIdAndMissionType(USER_ID, MissionType.LAUNCH_3_GAMES))
                .thenReturn(Optional.of(launchMission));
        when(missionRepository.findByUserIdAndMissionType(USER_ID, MissionType.PLAY_3_SESSIONS_1000))
                .thenReturn(Optional.of(playMission));
        when(missionRepository.findByUserId(USER_ID))
                .thenReturn(List.of(loginMission, launchMission, playMission));
        when(missionRepository.save(any(Mission.class))).thenAnswer(inv -> inv.getArgument(0));
        when(processedEventRepository.existsById(anyString())).thenReturn(false);
    }

    // ── Login streak ─────────────────────────────────────────────────────────

    @Test
    void handleLogin_firstDay_progressIsOne() {
        LocalDate today = LocalDate.now();
        when(loginRecordRepository.existsByUserIdAndLoginDate(USER_ID, today)).thenReturn(false);
        when(loginRecordRepository.save(any())).thenReturn(null);
        when(loginRecordRepository.findByUserIdOrderByLoginDateDesc(USER_ID))
                .thenReturn(List.of(loginRecord(today)));

        missionService.handleLogin(USERNAME, null);

        assertThat(loginMission.getProgress()).isEqualTo(1);
        assertThat(loginMission.isCompleted()).isFalse();
    }

    @Test
    void handleLogin_threConsecutiveDays_missionCompleted() {
        LocalDate today = LocalDate.now();
        when(loginRecordRepository.existsByUserIdAndLoginDate(USER_ID, today)).thenReturn(false);
        when(loginRecordRepository.save(any())).thenReturn(null);
        when(loginRecordRepository.findByUserIdOrderByLoginDateDesc(USER_ID))
                .thenReturn(List.of(
                        loginRecord(today),
                        loginRecord(today.minusDays(1)),
                        loginRecord(today.minusDays(2))));

        missionService.handleLogin(USERNAME, null);

        assertThat(loginMission.getProgress()).isEqualTo(3);
        assertThat(loginMission.isCompleted()).isTrue();
    }

    @Test
    void handleLogin_streakBrokenByGap_progressResetsToOne() {
        LocalDate today = LocalDate.now();
        when(loginRecordRepository.existsByUserIdAndLoginDate(USER_ID, today)).thenReturn(false);
        when(loginRecordRepository.save(any())).thenReturn(null);
        // today + 3 days ago (gap on day -1 and -2)
        when(loginRecordRepository.findByUserIdOrderByLoginDateDesc(USER_ID))
                .thenReturn(List.of(
                        loginRecord(today),
                        loginRecord(today.minusDays(3))));

        missionService.handleLogin(USERNAME, null);

        assertThat(loginMission.getProgress()).isEqualTo(1);
    }

    @Test
    void handleLogin_sameDayTwice_deduplicatedByExistCheck() {
        LocalDate today = LocalDate.now();
        // Second call: already logged in today
        when(loginRecordRepository.existsByUserIdAndLoginDate(USER_ID, today)).thenReturn(true);
        when(loginRecordRepository.findByUserIdOrderByLoginDateDesc(USER_ID))
                .thenReturn(List.of(loginRecord(today)));

        missionService.handleLogin(USERNAME, null);

        // No new record saved
        verify(loginRecordRepository, never()).save(any(LoginRecord.class));
        assertThat(loginMission.getProgress()).isEqualTo(1);
    }

    @Test
    void handleLogin_withExplicitDate_recordsThatDate() {
        LocalDate backdated = LocalDate.now().minusDays(2);
        when(loginRecordRepository.existsByUserIdAndLoginDate(USER_ID, backdated)).thenReturn(false);
        when(loginRecordRepository.save(any())).thenReturn(null);
        when(loginRecordRepository.findByUserIdOrderByLoginDateDesc(USER_ID))
                .thenReturn(List.of(loginRecord(backdated)));

        missionService.handleLogin(USERNAME, backdated);

        // saved with the supplied date; a single login is a streak of 1 (anchored on latest login)
        verify(loginRecordRepository).save(any(LoginRecord.class));
        assertThat(loginMission.getProgress()).isEqualTo(1);
    }

    // ── Play: double condition (sessions ≥ 3 AND score > 1000) ───────────────

    @Test
    void handlePlayEvent_threeSessionsButScoreBelow1000_notCompleted() {
        when(gamesPlayRecordRepository.save(any())).thenReturn(null);
        when(gamesPlayRecordRepository.countByUserId(USER_ID)).thenReturn(3L);
        when(gamesPlayRecordRepository.sumScoreByUserId(USER_ID)).thenReturn(900); // under 1000

        missionService.handlePlayEvent(playEvent(300));

        assertThat(playMission.isCompleted()).isFalse();
    }

    @Test
    void handlePlayEvent_threeSessionsAndScoreAbove1000_missionCompleted() {
        when(gamesPlayRecordRepository.save(any())).thenReturn(null);
        when(gamesPlayRecordRepository.countByUserId(USER_ID)).thenReturn(3L);
        when(gamesPlayRecordRepository.sumScoreByUserId(USER_ID)).thenReturn(1050);

        missionService.handlePlayEvent(playEvent(350));

        assertThat(playMission.isCompleted()).isTrue();
    }

    @Test
    void handlePlayEvent_lessThanThreeSessions_notCompleted() {
        when(gamesPlayRecordRepository.save(any())).thenReturn(null);
        when(gamesPlayRecordRepository.countByUserId(USER_ID)).thenReturn(2L);
        when(gamesPlayRecordRepository.sumScoreByUserId(USER_ID)).thenReturn(800);

        missionService.handlePlayEvent(playEvent(400));

        assertThat(playMission.isCompleted()).isFalse();
    }

    @Test
    void handlePlayEvent_duplicateEvent_skippedForIdempotency() {
        MissionEvent event = playEvent(400);
        when(processedEventRepository.existsById(event.eventId())).thenReturn(true); // already processed

        missionService.handlePlayEvent(event);

        verify(gamesPlayRecordRepository, never()).save(any());
        verify(processedEventRepository, never()).save(any());
        assertThat(playMission.getProgress()).isEqualTo(0);
    }

    // ── Reward: idempotency ───────────────────────────────────────────────────

    @Test
    void reward_allMissionsCompleted_grants777() {
        // Pre-complete all three missions
        loginMission.updateProgress(3);
        launchMission.updateProgress(3);
        playMission.updateProgress(3);

        // Trigger reward check via handlePlayEvent
        when(gamesPlayRecordRepository.save(any())).thenReturn(null);
        when(gamesPlayRecordRepository.countByUserId(USER_ID)).thenReturn(3L);
        when(gamesPlayRecordRepository.sumScoreByUserId(USER_ID)).thenReturn(1200);

        missionService.handlePlayEvent(playEvent(400));

        assertThat(user.getRewardPoints()).isEqualTo(777);
        assertThat(user.isRewardGranted()).isTrue();
    }

    @Test
    void reward_alreadyGranted_doesNotGrantAgain() {
        loginMission.updateProgress(3);
        launchMission.updateProgress(3);
        playMission.updateProgress(3);
        user.grantReward(777); // already rewarded

        when(gamesPlayRecordRepository.save(any())).thenReturn(null);
        when(gamesPlayRecordRepository.countByUserId(USER_ID)).thenReturn(4L);
        when(gamesPlayRecordRepository.sumScoreByUserId(USER_ID)).thenReturn(1500);

        missionService.handlePlayEvent(playEvent(400));

        // Still 777, not 1554
        assertThat(user.getRewardPoints()).isEqualTo(777);
        verify(userRepository, never()).save(user);
    }

    // ── NotFoundException ─────────────────────────────────────────────────────

    @Test
    void getMissions_unknownUser_throwsNotFoundException() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> missionService.getMissions("ghost"))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("ghost");
    }

    @Test
    void handleLaunchGame_invalidGameId_throwsNotFoundException() {
        when(gameRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> missionService.handleLaunchGame(USERNAME, 99L))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void handleLaunchGame_unknownUser_throwsNotFoundException() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> missionService.handleLaunchGame("ghost", 1L))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("ghost");
    }

    @Test
    void handlePlay_unknownUser_throwsNotFoundException() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> missionService.handlePlay("ghost", 1L, 100))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("ghost");
    }

    // ── Helper ────────────────────────────────────────────────────────────────

    private LoginRecord loginRecord(LocalDate date) {
        return new LoginRecord(USER_ID, date);
    }

    private MissionEvent playEvent(int score) {
        return MissionEvent.of(EventType.PLAY, USERNAME, USER_ID, 1L, score);
    }
}
