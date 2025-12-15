package com.ticketblitz.inventory_service.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "sections")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Section {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long eventId;

    @Column(nullable = false)
    private String name; // e.g., "VIP", "Gold"

    @Column(nullable = false)
    private int totalCapacity;

    @Column(nullable = false)
    private int availableSeats;

    @Column(nullable = false)
    private double price;

    // OPTIMISTIC LOCKING: This prevents race conditions at the DB level
    @Version
    private Long version;
}