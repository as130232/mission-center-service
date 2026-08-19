package com.example.demo.dto;

import com.example.demo.entity.Mission;
import com.example.demo.enums.MissionStatus;
import com.example.demo.enums.MissionType;

public record MissionView(
        MissionType missionType,
        String description,
        int progress,
        int target,
        MissionStatus status) {

    public static MissionView from(Mission mission) {
        return new MissionView(
                mission.getMissionType(),
                toDescription(mission.getMissionType()),
                mission.getProgress(),
                mission.getTarget(),
                mission.getStatus());
    }

    private static String toDescription(MissionType type) {
        return switch (type) {
            case LOGIN_3_DAYS -> "Log in for 3 consecutive days";
            case LAUNCH_3_GAMES -> "Launch at least 3 different games";
            case PLAY_3_SESSIONS_1000 -> "Play 3 sessions with a combined score over 1,000";
        };
    }
}
