package com.ticketblitz.inventory_service.service;

import com.ticketblitz.inventory_service.dto.BookingRequest;
import com.ticketblitz.inventory_service.entity.Booking;
import com.ticketblitz.inventory_service.entity.Section;
import com.ticketblitz.inventory_service.enums.BookingStatus;
import com.ticketblitz.inventory_service.exception.ResourceNotFoundException;
import com.ticketblitz.inventory_service.repository.BookingRepository;
import com.ticketblitz.inventory_service.repository.SectionRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class TicketService {

    private final SectionRepository sectionRepository;
    private final BookingRepository bookingRepository;
    private final StringRedisTemplate redisTemplate; // Built-in, high performance

    @Transactional
    public void processBooking(BookingRequest request) {
        String redisKey = "ticket_section_" + request.sectionId();

        // 1. FAST PATH: Atomic Decrement in Redis
        // This handles the high concurrency shock.
        Long remainingStock = redisTemplate.opsForValue().decrement(redisKey, request.quantity());

        if (remainingStock != null && remainingStock < 0) {
            // ROLLBACK REDIS: We oversold! Increment back and fail.
            redisTemplate.opsForValue().increment(redisKey, request.quantity());
            log.info("Redis: Sold out for Section {}", request.sectionId());
            saveFailedBooking(request, "SOLD_OUT_REDIS");
            return;
        }

        // 2. RELIABLE PATH: Database Update
        try {
            Section section = sectionRepository.findById(request.sectionId())
                    .orElseThrow(() -> new ResourceNotFoundException("Section not found with ID: " + request.sectionId()));

            if (section.getAvailableSeats() < request.quantity()) {
                // DB Double Check failed
                redisTemplate.opsForValue().increment(redisKey, request.quantity()); // Revert Redis
                saveFailedBooking(request, "SOLD_OUT_DB");
                return;
            }

            // Update DB inventory
            section.setAvailableSeats(section.getAvailableSeats() - request.quantity());
            sectionRepository.save(section); // @Version triggers Optimistic Locking here

            // 3. Save Confirmation
            Booking booking = new Booking();
            booking.setUserId(request.userId());
            booking.setEventId(request.eventId());
            booking.setSectionId(request.sectionId());
            booking.setQuantity(request.quantity());
            booking.setStatus(BookingStatus.CONFIRMED);
            booking.setCreatedAt(LocalDateTime.now());

            bookingRepository.save(booking);
            log.info("Booking CONFIRMED: ID {}", booking.getId());

        } catch (ObjectOptimisticLockingFailureException e) {
            // CONCURRENCY COLLISION in DB
            log.warn("Optimistic Lock Collision for Section {}", request.sectionId());

            // CRITICAL: Revert Redis count because DB save failed
            redisTemplate.opsForValue().increment(redisKey, request.quantity());
            // Todo : Write retry logic instead of direct fail.
            saveFailedBooking(request, "CONCURRENCY_ERROR");

        } catch (Exception e) {
            // General Error
            log.error("Error processing booking", e);
            redisTemplate.opsForValue().increment(redisKey, request.quantity()); // Revert Redis
            saveFailedBooking(request, "SYSTEM_ERROR");
        }
    }

    private void saveFailedBooking(BookingRequest request, String reason) {
        Booking booking = new Booking();
        booking.setUserId(request.userId());
        booking.setEventId(request.eventId());
        booking.setSectionId(request.sectionId());
        booking.setQuantity(request.quantity());
        booking.setStatus(BookingStatus.FAILED);
        booking.setCreatedAt(LocalDateTime.now());
        bookingRepository.save(booking);
    }
}
