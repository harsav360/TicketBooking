package com.ticketblitz.inventory_service.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.io.Serializable;

public record BookingRequest(
        @NotNull(message = "User ID is required")
        String userId,

        @NotNull(message = "Event ID is required")
        Long eventId,

        @NotNull(message = "Section ID is required")
        Long sectionId,

        @Min(value = 1, message = "Quantity must be at least 1")
        int quantity
) implements Serializable {}