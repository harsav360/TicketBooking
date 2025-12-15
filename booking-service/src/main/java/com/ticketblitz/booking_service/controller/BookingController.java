package com.ticketblitz.booking_service.controller;


import com.ticketblitz.booking_service.dto.BookingRequest;
import com.ticketblitz.booking_service.dto.BookingResponse;
import com.ticketblitz.booking_service.service.BookingProducer;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingProducer bookingProducer;

    public BookingController(BookingProducer bookingProducer) {
        this.bookingProducer = bookingProducer;
    }

    @PostMapping
    public ResponseEntity<BookingResponse> createBooking(@Valid @RequestBody BookingRequest request) {

        // Assign a Trace ID for tracking this request across services
        String requestId = UUID.randomUUID().toString();

        // Send to Kafka (Async)
        bookingProducer.sendMessage(request);

        // Return immediately
        BookingResponse response = new BookingResponse(
                requestId,
                "Booking request received successfully",
                LocalDateTime.now()
        );

        return ResponseEntity.accepted().body(response);
    }

}