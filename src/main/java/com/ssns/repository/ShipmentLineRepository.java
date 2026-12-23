package com.ssns.repository;

import com.ssns.domain.ShipmentLine;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentLineRepository extends JpaRepository<ShipmentLine, Long> {
}
