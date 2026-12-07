package com.clothing.erp.dto;

import com.clothing.erp.entity.CustomerType;
import com.clothing.erp.entity.PaymentMethod;
import com.clothing.erp.entity.PaymentStatus;
import com.clothing.erp.entity.SalesOrderStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class SalesDtos {

	private SalesDtos() {
	}

	public record CustomerDto(
			Long id,
			String code,
			String name,
			String customerType,
			String phone,
			String email,
			String address,
			String taxId,
			boolean active
	) {
	}

	public record CreateCustomerRequest(
			@NotBlank(message = "Customer code is required") String code,
			@NotBlank(message = "Customer name is required") String name,
			@NotNull(message = "Customer type is required") CustomerType customerType,
			String phone,
			String email,
			String address,
			String taxId
	) {
	}

	public record SalesOrderItemRequest(
			@NotNull(message = "Variant ID is required") Long variantId,
			@Min(value = 1, message = "Quantity must be at least 1") int quantity,
			@DecimalMin(value = "0.0", message = "Unit price cannot be negative") BigDecimal unitPrice
	) {
	}

	public record CreateSalesOrderRequest(
			@NotNull(message = "Customer is required") Long customerId,
			CustomerType channel,
			PaymentStatus paymentStatus,
			PaymentMethod paymentMethod,
			@DecimalMin(value = "0.0", message = "Discount cannot be negative") BigDecimal discountAmount,
			@DecimalMin(value = "0.0", message = "Tax rate cannot be negative") BigDecimal taxRatePercent,
			String notes,
			@NotEmpty(message = "At least one item is required") List<@Valid SalesOrderItemRequest> items
	) {
	}

	public record UpdatePaymentStatusRequest(
			@NotNull(message = "Payment status is required") PaymentStatus paymentStatus
	) {
	}

	public record UpdateOrderStatusRequest(
			@NotNull(message = "Order status is required") SalesOrderStatus status
	) {
	}

	public record SalesOrderItemDto(
			Long id,
			Long variantId,
			String sku,
			String productName,
			String size,
			String color,
			int quantity,
			BigDecimal unitPrice,
			BigDecimal lineTotal
	) {
	}

	public record SalesOrderDto(
			Long id,
			String invoiceNumber,
			Long customerId,
			String customerName,
			String customerPhone,
			String customerAddress,
			String channel,
			String status,
			String paymentStatus,
			String paymentMethod,
			String paymentProvider,
			String merchantAccountNumber,
			String transactionId,
			LocalDate orderDate,
			BigDecimal subtotal,
			BigDecimal discountAmount,
			BigDecimal taxAmount,
			BigDecimal totalAmount,
			String notes,
			String createdBy,
			List<SalesOrderItemDto> items
	) {
	}
}
