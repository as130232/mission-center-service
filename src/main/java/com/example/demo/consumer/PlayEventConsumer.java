package com.example.demo.consumer;

import com.example.demo.dto.MissionEvent;
import com.example.demo.service.MissionService;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
@RocketMQMessageListener(
        topic = "mission-events",
        selectorExpression = "PLAY",
        consumerGroup = "mission-play-consumer"
)
public class PlayEventConsumer implements RocketMQListener<MissionEvent> {

    private static final Logger log = LoggerFactory.getLogger(PlayEventConsumer.class);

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
