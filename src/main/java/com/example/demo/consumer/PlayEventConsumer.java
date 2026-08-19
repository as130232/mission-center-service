package com.example.demo.consumer;

import com.example.demo.dto.MissionEvent;
import com.example.demo.service.MissionService;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RocketMQMessageListener(
        topic = "mission-events",
        selectorExpression = "PLAY",
        consumerGroup = "mission-play-consumer"
)
public class PlayEventConsumer implements RocketMQListener<MissionEvent> {

    private final MissionService missionService;

    public PlayEventConsumer(MissionService missionService) {
        this.missionService = missionService;
    }

    @Override
    public void onMessage(MissionEvent event) {
        log.info("Received PLAY event: userId={}, gameId={}, score={}",
                event.userId(), event.gameId(), event.score());

        missionService.handlePlayEvent(event.username(), event.userId(), event.gameId(), event.score());
    }
}
