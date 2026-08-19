package com.example.demo.dto;

import com.example.demo.entity.Game;

public record GameView(
        Long id,
        String name
) {
    public static GameView from(Game game) {
        return new GameView(
                game.getId(),
                game.getName());
    }
}