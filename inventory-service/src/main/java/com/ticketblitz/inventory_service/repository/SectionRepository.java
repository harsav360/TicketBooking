package com.ticketblitz.inventory_service.repository;


import com.ticketblitz.inventory_service.entity.Section;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SectionRepository extends JpaRepository<Section, Long> {

    Optional<Section> findByEventIdAndId(Long eventId, Long sectionId);
}
