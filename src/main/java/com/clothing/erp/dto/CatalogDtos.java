package com.clothing.erp.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class CatalogDtos {

	private CatalogDtos() {
	}

	public record CategoryDto(Long id, String code, String name, String description) {
	}

	public record CreateCategoryRequest(
			@NotBlank(message = "Category code is required") String code,
			@NotBlank(message = "Category name is required") String name,
			String description
	) {
	}

	public record VariantDto(
			Long id,
			Long productId,
			String productName,
			String styleCode,
			String categoryName,
			String sku,
			String size,
			String color,
			String barcode,
			BigDecimal costPrice,
			BigDecimal wholesalePrice,
			BigDecimal retailPrice,
			int stockQuantity,
			int reorderLevel,
			boolean lowStock
	) {
	}

	public record CreateVariantRequest(
			@NotBlank(message = "SKU is required") String sku,
			@NotBlank(message = "Size is required") String size,
			@NotBlank(message = "Color is required") String color,
			String barcode,
			@NotNull(message = "Cost price is required") @DecimalMin(value = "0.0", message = "Cost price cannot be negative") BigDecimal costPrice,
			@DecimalMin(value = "0.0", message = "Wholesale price cannot be negative") BigDecimal wholesalePrice,
			@DecimalMin(value = "0.0", message = "Retail price cannot be negative") BigDecimal retailPrice,
			@Min(value = 0, message = "Initial stock cannot be negative") int stockQuantity,
			@Min(value = 0, message = "Reorder level cannot be negative") int reorderLevel
	) {
	}

	public record ProductDto(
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
			boolean active,
			int totalStock,
			LocalDateTime createdAt,
			List<VariantDto> variants
	) {
	}

	public record CreateProductRequest(
			String styleCode,
			@NotBlank(message = "Product name is required") String name,
			String brand,
			@NotNull(message = "Category is required") Long categoryId,
			String season,
			String fabric,
			String description,
			String imageUrl,
			List<@Valid CreateVariantRequest> variants
	) {
	}

	public record UpdateProductImageRequest(
			@NotBlank(message = "Image URL is required") String imageUrl
	) {
	}

	public record UpdateProductRequest(
			@NotBlank(message = "Product name is required") String name,
			String brand,
			@NotNull(message = "Category is required") Long categoryId,
			String season,
			String fabric,
			String description,
			Boolean active
	) {
	}

	public record UpdateVariantRequest(
			@NotBlank(message = "Size is required") String size,
			@NotBlank(message = "Color is required") String color,
			String barcode,
			@NotNull(message = "Cost price is required") @DecimalMin(value = "0.0", message = "Cost price cannot be negative") BigDecimal costPrice,
			@DecimalMin(value = "0.0", message = "Wholesale price cannot be negative") BigDecimal wholesalePrice,
			@DecimalMin(value = "0.0", message = "Retail price cannot be negative") BigDecimal retailPrice,
			@Min(value = 0, message = "Reorder level cannot be negative") int reorderLevel
	) {
	}

	public record PricingRuleDto(
			@NotNull(message = "Wholesale markup % is required") @DecimalMin(value = "0.0", message = "Markup cannot be negative") BigDecimal wholesaleMarkupPercent,
			@NotNull(message = "Retail markup % is required") @DecimalMin(value = "0.0", message = "Markup cannot be negative") BigDecimal retailMarkupPercent
	) {
	}
}
