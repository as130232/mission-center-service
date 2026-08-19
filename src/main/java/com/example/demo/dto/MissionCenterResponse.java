package com.example.demo.dto;

import java.util.List;

public record MissionCenterResponse(
        String username,
        List<MissionView> missions,
        boolean rewardGranted,
        int rewardPoints) {}
