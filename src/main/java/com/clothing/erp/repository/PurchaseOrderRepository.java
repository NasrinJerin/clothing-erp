package com.clothing.erp.repository;

import com.clothing.erp.entity.PurchaseOrder;
import com.clothing.erp.entity.PurchaseOrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {

	@Query("SELECT DISTINCT po FROM PurchaseOrder po JOIN FETCH po.supplier LEFT JOIN FETCH po.items i LEFT JOIN FETCH i.variant v LEFT JOIN FETCH v.product ORDER BY po.id DESC")
	List<PurchaseOrder> findAllWithDetails();

	@Query("SELECT po FROM PurchaseOrder po JOIN FETCH po.supplier LEFT JOIN FETCH po.items i LEFT JOIN FETCH i.variant v LEFT JOIN FETCH v.product WHERE po.id = :id")
	Optional<PurchaseOrder> findByIdWithDetails(Long id);

	long countByStatus(PurchaseOrderStatus status);
}
