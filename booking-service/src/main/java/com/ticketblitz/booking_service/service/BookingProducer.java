package com.ticketblitz.booking_service.service;


import com.ticketblitz.booking_service.dto.BookingRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

@Service
public class BookingProducer {

    private final KafkaTemplate<String, BookingRequest> kafkaTemplate;
    private final String topicName;

    public BookingProducer(KafkaTemplate<String, BookingRequest> kafkaTemplate,
                           @Value("${ticketblitz.kafka.topic}") String topicName) {
        this.kafkaTemplate = kafkaTemplate;
        this.topicName = topicName;
    }

    public void sendMessage(BookingRequest request) {
        // KEY STRATEGY: Use sectionId as the partition Key.
        // This guarantees that all bookings for the same section go to the same partition,
        // maintaining the order of requests for that specific section.
        String key = String.valueOf(request.sectionId());

        CompletableFuture<SendResult<String, BookingRequest>> future =
                kafkaTemplate.send(topicName, key, request);

        future.whenComplete((result, ex) -> {
            if (ex == null) {
                // In production, use a Logger (SLF4J) instead of System.out
                // System.out.println("Sent message with offset=[" + result.getRecordMetadata().offset() + "]");
            } else {
                // This is where you would log to an alerting system (e.g., Sentry/Datadog)
                System.err.println("Unable to send message: " + ex.getMessage());
            }
        });
    }
}
