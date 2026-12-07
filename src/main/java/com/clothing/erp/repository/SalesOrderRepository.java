package com.clothing.erp.repository;

import com.clothing.erp.entity.PaymentStatus;
import com.clothing.erp.entity.SalesOrder;
import com.clothing.erp.entity.SalesOrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface SalesOrderRepository extends JpaRepository<SalesOrder, Long> {

	@Query("SELECT DISTINCT so FROM SalesOrder so JOIN FETCH so.customer LEFT JOIN FETCH so.items i LEFT JOIN FETCH i.variant v LEFT JOIN FETCH v.product ORDER BY so.id DESC")
	List<SalesOrder> findAllWithDetails();

	@Query("SELECT so FROM SalesOrder so JOIN FETCH so.customer LEFT JOIN FETCH so.items i LEFT JOIN FETCH i.variant v LEFT JOIN FETCH v.product WHERE so.id = :id")
	Optional<SalesOrder> findByIdWithDetails(Long id);

	@Query("SELECT so FROM SalesOrder so JOIN FETCH so.customer LEFT JOIN FETCH so.items i LEFT JOIN FETCH i.variant v LEFT JOIN FETCH v.product WHERE UPPER(so.invoiceNumber) = UPPER(:invoiceNumber)")
	Optional<SalesOrder> findByInvoiceNumberWithDetails(String invoiceNumber);

	List<SalesOrder> findByStatusNot(SalesOrderStatus status);

	boolean existsByInvoiceNumberIgnoreCase(String invoiceNumber);

	boolean existsByStatusAndPaymentStatus(SalesOrderStatus status, PaymentStatus paymentStatus);
}
