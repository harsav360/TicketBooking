package com.ticketblitz.inventory_service.service;

import com.ticketblitz.inventory_service.dto.BookingRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryConsumer {

    private final TicketService ticketService;

    @KafkaListener(
            topics = "${ticketblitz.kafka.topic}",
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void consumeBookingRequest(BookingRequest request) {
        log.info("Received Booking Request from Kafka: {}", request);

        // Pass to the "Brain"
        ticketService.processBooking(request);
    }
}
