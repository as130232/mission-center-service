package com.example.demo.controller;

import com.example.demo.dto.*;
import com.example.demo.service.MissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Mission Center", description = "New-user 30-day mission APIs")
@RestController
public class MissionController {

    private final MissionService missionService;

    public MissionController(MissionService missionService) {
        this.missionService = missionService;
    }

    @Operation(summary = "Record a user login",
            description = "Creates the user on first login. Optional 'date' backdates the login for testing the consecutive-day mission.")
    @PostMapping("/login")
    public ResponseEntity<Void> login(@Valid @RequestBody LoginRequest request) {
        missionService.handleLogin(request.username(), request.date());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "Record a game launch", description = "User must already exist. Deduplicated per game.")
    @PostMapping("/launchGame")
    public ResponseEntity<Void> launchGame(@Valid @RequestBody LaunchGameRequest request) {
        missionService.handleLaunchGame(request.username(), request.gameId());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "Record a gameplay session",
            description = "Published asynchronously to RocketMQ; returns 202 Accepted.")
    @PostMapping("/play")
    public ResponseEntity<Void> play(@Valid @RequestBody PlayRequest request) {
        missionService.handlePlay(request.username(), request.gameId(), request.score());
        return ResponseEntity.accepted().build();
    }

    @Operation(summary = "Get mission progress and reward status")
    @GetMapping("/missions")
    public ResponseEntity<MissionCenterResponse> getMissions(@RequestParam String username) {
        return ResponseEntity.ok(missionService.getMissions(username));
    }

    @Operation(summary = "List available games")
    @GetMapping("/games")
    public ResponseEntity<GameResponse> getGames() {
        return ResponseEntity.ok(missionService.getGames());
    }
}
