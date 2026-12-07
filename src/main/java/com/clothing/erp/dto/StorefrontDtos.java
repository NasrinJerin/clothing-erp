package com.clothing.erp.dto;

import com.clothing.erp.entity.CustomerType;
import com.clothing.erp.entity.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public final class StorefrontDtos {

	private StorefrontDtos() {
	}

	public record StorefrontVariantDto(
			Long id,
			String sku,
			String size,
			String color,
			BigDecimal retailPrice,
			BigDecimal wholesalePrice,
			int availableStock
	) {
	}

	public record StorefrontProductDto(
			Long id,
			String styleCode,
			String name,
			String brand,
			Long categoryId,
			String categoryName,
			String season,
			String fabric,
			String description,
			String imageUrl,
			int totalAvailableStock,
			List<StorefrontVariantDto> variants
	) {
	}

	public record StorefrontCatalogResponse(
			List<CatalogDtos.CategoryDto> categories,
			List<StorefrontProductDto> products
	) {
	}

	public record CheckoutItemRequest(
			@NotNull(message = "Product variant is required") Long variantId,
			@Min(value = 1, message = "Quantity must be at least 1") int quantity
	) {
	}

	public record StorefrontOrderRequest(
			@NotBlank(message = "Full name is required") String customerName,
			@NotBlank(message = "Phone number is required") String phone,
			String email,
			@NotBlank(message = "Delivery address is required") String address,
			CustomerType channel,
			PaymentMethod paymentMethod,
			Long paymentAccountId,
			String transactionId,
			String cardHolderName,
			String cardNumber,
			String cardExpiry,
			String cardCvc,
			String notes,
			@NotEmpty(message = "Cart cannot be empty") List<@Valid CheckoutItemRequest> items
	) {
	}
}
