package com.ticketblitz.inventory_service.util;

import com.ticketblitz.inventory_service.entity.Section;
import com.ticketblitz.inventory_service.repository.SectionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final SectionRepository sectionRepository;
    private final StringRedisTemplate redisTemplate;

    @Override
    public void run(String... args) throws Exception {
        // ID 1 is our test case
        long sectionId = 1L;

        if (sectionRepository.count() == 0) {
            System.out.println("--- Seeding Data for Demo ---");

            // 1. Create DB Record
            Section vipSection = new Section();
            vipSection.setEventId(101L); // Example Event ID
            vipSection.setName("VIP Front Row");
            vipSection.setTotalCapacity(100);
            vipSection.setAvailableSeats(100);
            vipSection.setPrice(150.00);
            vipSection.setVersion(0L); // Init version

            sectionRepository.save(vipSection);

            // 2. Sync to Redis (The Cache Warm-up)
            // Key format: ticket_section_{id}
            String redisKey = "ticket_section_" + vipSection.getId();
            redisTemplate.opsForValue().set(redisKey, String.valueOf(vipSection.getAvailableSeats()));

            System.out.println("--- Data Seeded: Section ID " + vipSection.getId() + " initialized with 100 seats in DB and Redis ---");
        }
    }
}