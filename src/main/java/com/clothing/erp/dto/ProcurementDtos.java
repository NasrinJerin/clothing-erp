package com.clothing.erp.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class ProcurementDtos {

	private ProcurementDtos() {
	}

	public record SupplierDto(
			Long id,
			String code,
			String name,
			String contactPerson,
			String phone,
			String email,
			String address,
			String paymentTerms,
			boolean active
	) {
	}

	public record CreateSupplierRequest(
			@NotBlank(message = "Supplier code is required") String code,
			@NotBlank(message = "Supplier name is required") String name,
			String contactPerson,
			String phone,
			String email,
			String address,
			String paymentTerms
	) {
	}

	public record PurchaseOrderItemRequest(
			@NotNull(message = "Variant ID is required") Long variantId,
			@Min(value = 1, message = "Quantity must be at least 1") int quantity,
			@DecimalMin(value = "0.0", message = "Unit cost cannot be negative") BigDecimal unitCost
	) {
	}

	public record CreatePurchaseOrderRequest(
			@NotNull(message = "Supplier is required") Long supplierId,
			LocalDate expectedDate,
			String notes,
			@NotEmpty(message = "At least one item is required") List<@Valid PurchaseOrderItemRequest> items
	) {
	}

	public record PurchaseOrderItemDto(
			Long id,
			Long variantId,
			String sku,
			String productName,
			String size,
			String color,
			int quantity,
			BigDecimal unitCost,
			BigDecimal lineTotal
	) {
	}

	public record PurchaseOrderDto(
			Long id,
			String poNumber,
			Long supplierId,
			String supplierName,
			String status,
			LocalDate orderDate,
			LocalDate expectedDate,
			LocalDate receivedDate,
			BigDecimal totalAmount,
			String notes,
			String createdBy,
			List<PurchaseOrderItemDto> items
	) {
	}
}
