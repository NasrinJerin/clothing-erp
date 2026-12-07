package com.clothing.erp.repository;

import com.clothing.erp.entity.StockMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

	@Query("SELECT m FROM StockMovement m JOIN FETCH m.variant v JOIN FETCH v.product ORDER BY m.createdAt DESC, m.id DESC")
	List<StockMovement> findAllWithDetails();
}
