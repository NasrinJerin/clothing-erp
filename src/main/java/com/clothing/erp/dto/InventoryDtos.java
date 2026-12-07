package com.clothing.erp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public final class InventoryDtos {

	private InventoryDtos() {
	}

	public record StockAdjustmentRequest(
			@NotNull(message = "Variant ID is required") Long variantId,
			@NotNull(message = "Quantity change is required") Integer quantityChange,
			@NotBlank(message = "Reason note is required") String note
	) {
	}

	public record StockMovementDto(
			Long id,
			Long variantId,
			String sku,
			String productName,
			String size,
			String color,
			String movementType,
			int quantityChange,
			int balanceAfter,
			String referenceCode,
			String note,
			String performedBy,
			LocalDateTime createdAt
	) {
	}
}
