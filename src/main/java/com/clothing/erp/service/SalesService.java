package com.clothing.erp.service;

import com.clothing.erp.dto.SalesDtos.CreateCustomerRequest;
import com.clothing.erp.dto.SalesDtos.CreateSalesOrderRequest;
import com.clothing.erp.dto.SalesDtos.CustomerDto;
import com.clothing.erp.dto.SalesDtos.SalesOrderDto;
import com.clothing.erp.dto.SalesDtos.SalesOrderItemDto;
import com.clothing.erp.dto.SalesDtos.SalesOrderItemRequest;
import com.clothing.erp.entity.Customer;
import com.clothing.erp.entity.CustomerType;
import com.clothing.erp.entity.PaymentMethod;
import com.clothing.erp.entity.PaymentStatus;
import com.clothing.erp.entity.ProductVariant;
import com.clothing.erp.entity.SalesOrder;
import com.clothing.erp.entity.SalesOrderItem;
import com.clothing.erp.entity.SalesOrderStatus;
import com.clothing.erp.entity.StockMovement;
import com.clothing.erp.entity.StockMovementType;
import com.clothing.erp.exception.BadRequestException;
import com.clothing.erp.exception.ResourceNotFoundException;
import com.clothing.erp.repository.CustomerRepository;
import com.clothing.erp.repository.ProductVariantRepository;
import com.clothing.erp.repository.SalesOrderRepository;
import com.clothing.erp.repository.StockMovementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

@Service
public class SalesService {

	private final CustomerRepository customerRepository;
	private final SalesOrderRepository salesOrderRepository;
	private final ProductVariantRepository variantRepository;
	private final StockMovementRepository stockMovementRepository;

	public SalesService(CustomerRepository customerRepository,
	                    SalesOrderRepository salesOrderRepository,
	                    ProductVariantRepository variantRepository,
	                    StockMovementRepository stockMovementRepository) {
		this.customerRepository = customerRepository;
		this.salesOrderRepository = salesOrderRepository;
		this.variantRepository = variantRepository;
		this.stockMovementRepository = stockMovementRepository;
	}

	@Transactional(readOnly = true)
	public List<CustomerDto> listCustomers() {
		return customerRepository.findAllByOrderByNameAsc().stream()
				.map(this::toCustomerDto)
				.toList();
	}

	@Transactional
	public CustomerDto createCustomer(CreateCustomerRequest request) {
		String code = request.code().trim().toUpperCase();
		if (customerRepository.existsByCodeIgnoreCase(code)) {
			throw new BadRequestException("Customer code already exists: " + code);
		}
		Customer customer = new Customer();
		customer.setCode(code);
		customer.setName(request.name().trim());
		customer.setCustomerType(request.customerType());
		customer.setPhone(request.phone());
		customer.setEmail(request.email());
		customer.setAddress(request.address());
		customer.setTaxId(request.taxId());
		customer.setActive(true);
		return toCustomerDto(customerRepository.save(customer));
	}

	@Transactional(readOnly = true)
	public List<SalesOrderDto> listSalesOrders() {
		return salesOrderRepository.findAllWithDetails().stream()
				.map(this::toSalesOrderDto)
				.toList();
	}

	@Transactional(readOnly = true)
	public SalesOrderDto getSalesOrder(Long id) {
		SalesOrder order = salesOrderRepository.findByIdWithDetails(id)
				.orElseThrow(() -> new ResourceNotFoundException("Sales order not found: " + id));
		return toSalesOrderDto(order);
	}

	@Transactional
	public SalesOrderDto createSalesOrder(CreateSalesOrderRequest request, String actor) {
		return createSalesOrder(request, actor, null, null, null);
	}

	@Transactional
	public SalesOrderDto createSalesOrder(CreateSalesOrderRequest request, String actor,
	                                      String paymentProvider, String merchantAccountNumber, String transactionId) {
		Customer customer = customerRepository.findById(request.customerId())
				.orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + request.customerId()));

		CustomerType channel = request.channel() != null ? request.channel() : customer.getCustomerType();

		SalesOrder order = new SalesOrder();
		order.setInvoiceNumber(generateInvoiceNumber());
		order.setCustomer(customer);
		order.setChannel(channel);
		order.setStatus(SalesOrderStatus.CONFIRMED);
		order.setPaymentStatus(request.paymentStatus() != null ? request.paymentStatus() : PaymentStatus.PAID);
		order.setPaymentMethod(request.paymentMethod() != null ? request.paymentMethod() : PaymentMethod.CASH);
		order.setPaymentProvider(paymentProvider);
		order.setMerchantAccountNumber(merchantAccountNumber);
		order.setTransactionId(transactionId);
		order.setOrderDate(LocalDate.now());
		order.setNotes(request.notes());
		order.setCreatedBy(actor);

		BigDecimal subtotal = BigDecimal.ZERO;
		for (SalesOrderItemRequest itemReq : request.items()) {
			ProductVariant variant = variantRepository.findByIdWithProduct(itemReq.variantId())
					.orElseThrow(() -> new ResourceNotFoundException("Product variant not found: " + itemReq.variantId()));

			if (variant.getStockQuantity() < itemReq.quantity()) {
				throw new BadRequestException("Insufficient stock for SKU " + variant.getSku()
						+ ". Requested: " + itemReq.quantity() + ", Available: " + variant.getStockQuantity());
			}

			BigDecimal defaultPrice = channel == CustomerType.WHOLESALE
					? variant.getWholesalePrice()
					: variant.getRetailPrice();
			BigDecimal unitPrice = itemReq.unitPrice() != null ? itemReq.unitPrice() : defaultPrice;
			BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(itemReq.quantity()));

			SalesOrderItem item = new SalesOrderItem();
			item.setVariant(variant);
			item.setQuantity(itemReq.quantity());
			item.setUnitPrice(unitPrice);
			item.setLineTotal(lineTotal);
			order.addItem(item);

			int remainingStock = variant.getStockQuantity() - itemReq.quantity();
			variant.setStockQuantity(remainingStock);
			variantRepository.save(variant);

			StockMovement movement = new StockMovement();
			movement.setVariant(variant);
			movement.setMovementType(StockMovementType.SALE_OUT);
			movement.setQuantityChange(-itemReq.quantity());
			movement.setBalanceAfter(remainingStock);
			movement.setReferenceCode(order.getInvoiceNumber());
			movement.setNote("Sold to " + customer.getName() + " (" + channel + ")");
			movement.setPerformedBy(actor);
			stockMovementRepository.save(movement);

			subtotal = subtotal.add(lineTotal);
		}

		BigDecimal discount = request.discountAmount() != null ? request.discountAmount() : BigDecimal.ZERO;
		if (discount.compareTo(subtotal) > 0) {
			throw new BadRequestException("Discount cannot exceed order subtotal.");
		}
		BigDecimal taxable = subtotal.subtract(discount);
		BigDecimal taxRate = request.taxRatePercent() != null ? request.taxRatePercent() : BigDecimal.ZERO;
		BigDecimal taxAmount = taxable.multiply(taxRate)
				.divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
		BigDecimal totalAmount = taxable.add(taxAmount);

		order.setSubtotal(subtotal);
		order.setDiscountAmount(discount);
		order.setTaxAmount(taxAmount);
		order.setTotalAmount(totalAmount);

		SalesOrder saved = salesOrderRepository.save(order);
		return toSalesOrderDto(salesOrderRepository.findByIdWithDetails(saved.getId()).orElse(saved));
	}

	@Transactional
	public SalesOrderDto updatePaymentStatus(Long id, PaymentStatus paymentStatus) {
		SalesOrder order = salesOrderRepository.findByIdWithDetails(id)
				.orElseThrow(() -> new ResourceNotFoundException("Sales order not found: " + id));
		if (order.getStatus() == SalesOrderStatus.CANCELLED) {
			throw new BadRequestException("Cannot update payment on a cancelled order.");
		}
		order.setPaymentStatus(paymentStatus);
		salesOrderRepository.save(order);
		return toSalesOrderDto(order);
	}

	@Transactional
	public SalesOrderDto updateOrderStatus(Long id, SalesOrderStatus newStatus, String actor) {
		SalesOrder order = salesOrderRepository.findByIdWithDetails(id)
				.orElseThrow(() -> new ResourceNotFoundException("Sales order not found: " + id));
		SalesOrderStatus currentStatus = order.getStatus();
		if (currentStatus == newStatus) {
			return toSalesOrderDto(order);
		}

		// Transitioning to CANCELLED restores stock
		if (newStatus == SalesOrderStatus.CANCELLED) {
			return cancelSalesOrder(id, actor);
		}

		// Re-activating a previously CANCELLED order validates & re-deducts stock
		if (currentStatus == SalesOrderStatus.CANCELLED) {
			for (SalesOrderItem item : order.getItems()) {
				ProductVariant variant = item.getVariant();
				if (variant.getStockQuantity() < item.getQuantity()) {
					throw new BadRequestException("Insufficient stock to reopen order for SKU " + variant.getSku()
							+ ". Needed: " + item.getQuantity() + ", Available: " + variant.getStockQuantity());
				}
			}
			for (SalesOrderItem item : order.getItems()) {
				ProductVariant variant = item.getVariant();
				int remainingStock = variant.getStockQuantity() - item.getQuantity();
				variant.setStockQuantity(remainingStock);
				variantRepository.save(variant);

				StockMovement movement = new StockMovement();
				movement.setVariant(variant);
				movement.setMovementType(StockMovementType.SALE_OUT);
				movement.setQuantityChange(-item.getQuantity());
				movement.setBalanceAfter(remainingStock);
				movement.setReferenceCode(order.getInvoiceNumber());
				movement.setNote("Stock deducted on order reactivation (" + newStatus + ")");
				movement.setPerformedBy(actor);
				stockMovementRepository.save(movement);
			}
		}

		order.setStatus(newStatus);
		salesOrderRepository.save(order);
		return toSalesOrderDto(order);
	}

	@Transactional
	public SalesOrderDto cancelSalesOrder(Long id, String actor) {
		SalesOrder order = salesOrderRepository.findByIdWithDetails(id)
				.orElseThrow(() -> new ResourceNotFoundException("Sales order not found: " + id));
		if (order.getStatus() == SalesOrderStatus.CANCELLED) {
			throw new BadRequestException("Sales order is already cancelled.");
		}
		if (order.getPaymentStatus() == PaymentStatus.PAID) {
			throw new BadRequestException("Paid orders cannot be cancelled.");
		}

		for (SalesOrderItem item : order.getItems()) {
			ProductVariant variant = item.getVariant();
			int restoredStock = variant.getStockQuantity() + item.getQuantity();
			variant.setStockQuantity(restoredStock);
			variantRepository.save(variant);

			StockMovement movement = new StockMovement();
			movement.setVariant(variant);
			movement.setMovementType(StockMovementType.RETURN_IN);
			movement.setQuantityChange(item.getQuantity());
			movement.setBalanceAfter(restoredStock);
			movement.setReferenceCode(order.getInvoiceNumber());
			movement.setNote("Stock restored from cancelled invoice");
			movement.setPerformedBy(actor);
			stockMovementRepository.save(movement);
		}

		order.setStatus(SalesOrderStatus.CANCELLED);
		salesOrderRepository.save(order);
		return toSalesOrderDto(order);
	}

	private String generateInvoiceNumber() {
		int year = LocalDate.now().getYear();
		long seq = salesOrderRepository.count() + 1;
		String candidate = "INV-%d-%04d".formatted(year, seq);
		while (salesOrderRepository.existsByInvoiceNumberIgnoreCase(candidate)) {
			seq++;
			candidate = "INV-%d-%04d".formatted(year, seq);
		}
		return candidate;
	}

	private CustomerDto toCustomerDto(Customer c) {
		return new CustomerDto(
				c.getId(),
				c.getCode(),
				c.getName(),
				c.getCustomerType().name(),
				c.getPhone(),
				c.getEmail(),
				c.getAddress(),
				c.getTaxId(),
				c.isActive()
		);
	}

	public SalesOrderDto toSalesOrderDto(SalesOrder so) {
		List<SalesOrderItemDto> items = so.getItems().stream()
				.map(i -> new SalesOrderItemDto(
						i.getId(),
						i.getVariant().getId(),
						i.getVariant().getSku(),
						i.getVariant().getProduct().getName(),
						i.getVariant().getSize(),
						i.getVariant().getColor(),
						i.getQuantity(),
						i.getUnitPrice(),
						i.getLineTotal()
				))
				.toList();

		return new SalesOrderDto(
				so.getId(),
				so.getInvoiceNumber(),
				so.getCustomer().getId(),
				so.getCustomer().getName(),
				so.getCustomer().getPhone(),
				so.getCustomer().getAddress(),
				so.getChannel().name(),
				so.getStatus().name(),
				so.getPaymentStatus().name(),
				so.getPaymentMethod().name(),
				so.getPaymentProvider(),
				so.getMerchantAccountNumber(),
				so.getTransactionId(),
				so.getOrderDate(),
				so.getSubtotal(),
				so.getDiscountAmount(),
				so.getTaxAmount(),
				so.getTotalAmount(),
				so.getNotes(),
				so.getCreatedBy(),
				items
		);
	}
}
