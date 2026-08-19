package com.example.demo.controller;

import com.example.demo.dto.*;
import com.example.demo.service.MissionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class MissionController {

    private final MissionService missionService;

    public MissionController(MissionService missionService) {
        this.missionService = missionService;
    }

    @PostMapping("/login")
    public ResponseEntity<Void> login(@Valid @RequestBody LoginRequest request) {
        missionService.handleLogin(request.username(), request.date());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/launchGame")
    public ResponseEntity<Void> launchGame(@Valid @RequestBody LaunchGameRequest request) {
        missionService.handleLaunchGame(request.username(), request.gameId());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/play")
    public ResponseEntity<Void> play(@Valid @RequestBody PlayRequest request) {
        missionService.handlePlay(request.username(), request.gameId(), request.score());
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/missions")
    public ResponseEntity<MissionCenterResponse> getMissions(@RequestParam String username) {
        return ResponseEntity.ok(missionService.getMissions(username));
    }

    @GetMapping("/games")
    public ResponseEntity<GameResponse> getGames() {
        return ResponseEntity.ok(missionService.getGames());
    }
}
