package com.example.demo.producer;

import com.example.demo.dto.MissionEvent;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.stereotype.Component;

@Component
public class EventProducer {

    private static final String TOPIC = "mission-events";

    private final RocketMQTemplate rocketMQTemplate;

    public EventProducer(RocketMQTemplate rocketMQTemplate) {
        this.rocketMQTemplate = rocketMQTemplate;
    }

    public void sendPlayEvent(MissionEvent event) {
        rocketMQTemplate.convertAndSend(TOPIC + ":PLAY", event);
    }
}
