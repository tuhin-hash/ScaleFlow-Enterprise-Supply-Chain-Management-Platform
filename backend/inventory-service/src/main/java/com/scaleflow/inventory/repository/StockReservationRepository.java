package com.scaleflow.inventory.repository;

import com.scaleflow.inventory.domain.StockReservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface StockReservationRepository extends JpaRepository<StockReservation, UUID> {
}
