package com.example.demo.producer;

import com.example.demo.dto.MissionEvent;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class EventProducer {

    private static final String TOPIC = "mission-events";

    private final RocketMQTemplate rocketMQTemplate;

    public EventProducer(RocketMQTemplate rocketMQTemplate) {
        this.rocketMQTemplate = rocketMQTemplate;
    }

    public void sendPlayEvent(MissionEvent event) {
        log.debug("Sending PLAY event for userId={}, gameId={}, score={}",
                event.userId(), event.gameId(), event.score());
        rocketMQTemplate.convertAndSend(TOPIC + ":PLAY", event);
    }
}
