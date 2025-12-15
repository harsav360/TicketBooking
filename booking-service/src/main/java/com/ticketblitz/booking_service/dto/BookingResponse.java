package com.ticketblitz.booking_service.dto;

import java.time.LocalDateTime;

// A simple record for the API response
public record BookingResponse(String requestId, String message, LocalDateTime timestamp) {}