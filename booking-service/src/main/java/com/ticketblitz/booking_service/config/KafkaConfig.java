package com.ticketblitz.booking_service.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {

    @Value("${ticketblitz.kafka.topic}")
    private String topicName;

    @Bean
    public NewTopic ticketBookingTopic() {
        return TopicBuilder.name(topicName)
                .partitions(3)  // 3 partitions allow us to scale up to 3 concurrent consumers later
                .replicas(1)    // 1 replica for Docker/Dev (Production usually needs 3)
                .build();
    }
}