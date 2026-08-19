package com.example.demo.dto;

import java.util.List;

public record GameResponse(
    List<GameView> games
){ }
