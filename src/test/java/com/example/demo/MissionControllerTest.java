package com.example.demo;

import com.example.demo.controller.MissionController;
import com.example.demo.dto.MissionCenterResponse;
import com.example.demo.exception.NotFoundException;
import com.example.demo.service.MissionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MissionController.class)
class MissionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MissionService missionService;

    @Test
    void login_valid_returns200() throws Exception {
        mockMvc.perform(post("/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\"}"))
                .andExpect(status().isOk());
        verify(missionService).handleLogin(eq("alice"), any());
    }

    @Test
    void login_blankUsername_returns400() throws Exception {
        mockMvc.perform(post("/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(missionService);
    }

    @Test
    void launchGame_valid_returns200() throws Exception {
        mockMvc.perform(post("/launchGame")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"gameId\":1}"))
                .andExpect(status().isOk());
    }

    @Test
    void launchGame_invalidGameId_returns400() throws Exception {
        mockMvc.perform(post("/launchGame")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"gameId\":-1}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(missionService);
    }

    @Test
    void play_valid_returns202Accepted() throws Exception {
        mockMvc.perform(post("/play")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"gameId\":1,\"score\":400}"))
                .andExpect(status().isAccepted());
    }

    @Test
    void getMissions_returnsResponse() throws Exception {
        when(missionService.getMissions("alice"))
                .thenReturn(new MissionCenterResponse("alice", List.of(), true, 777));

        mockMvc.perform(get("/missions").param("username", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.rewardPoints").value(777))
                .andExpect(jsonPath("$.rewardGranted").value(true));
    }

    @Test
    void getMissions_unknownUser_returns404() throws Exception {
        when(missionService.getMissions("ghost"))
                .thenThrow(new NotFoundException("User not found: ghost"));

        mockMvc.perform(get("/missions").param("username", "ghost"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("User not found: ghost"));
    }

    @Test
    void getGames_returns200() throws Exception {
        when(missionService.getGames())
                .thenReturn(new com.example.demo.dto.GameResponse(List.of()));

        mockMvc.perform(get("/games"))
                .andExpect(status().isOk());
    }
}
