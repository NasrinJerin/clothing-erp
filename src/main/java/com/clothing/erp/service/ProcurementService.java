package com.clothing.erp.service;

import com.clothing.erp.dto.ProcurementDtos.CreatePurchaseOrderRequest;
import com.clothing.erp.dto.ProcurementDtos.CreateSupplierRequest;
import com.clothing.erp.dto.ProcurementDtos.PurchaseOrderDto;
import com.clothing.erp.dto.ProcurementDtos.PurchaseOrderItemDto;
import com.clothing.erp.dto.ProcurementDtos.PurchaseOrderItemRequest;
import com.clothing.erp.dto.ProcurementDtos.SupplierDto;
import com.clothing.erp.entity.ProductVariant;
import com.clothing.erp.entity.PurchaseOrder;
import com.clothing.erp.entity.PurchaseOrderItem;
import com.clothing.erp.entity.PurchaseOrderStatus;
import com.clothing.erp.entity.StockMovement;
import com.clothing.erp.entity.StockMovementType;
import com.clothing.erp.entity.Supplier;
import com.clothing.erp.exception.BadRequestException;
import com.clothing.erp.exception.ResourceNotFoundException;
import com.clothing.erp.repository.ProductVariantRepository;
import com.clothing.erp.repository.PurchaseOrderRepository;
import com.clothing.erp.repository.StockMovementRepository;
import com.clothing.erp.repository.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class ProcurementService {

	private final SupplierRepository supplierRepository;
	private final PurchaseOrderRepository purchaseOrderRepository;
	private final ProductVariantRepository variantRepository;
	private final StockMovementRepository stockMovementRepository;

	public ProcurementService(SupplierRepository supplierRepository,
	                          PurchaseOrderRepository purchaseOrderRepository,
	                          ProductVariantRepository variantRepository,
	                          StockMovementRepository stockMovementRepository) {
		this.supplierRepository = supplierRepository;
		this.purchaseOrderRepository = purchaseOrderRepository;
		this.variantRepository = variantRepository;
		this.stockMovementRepository = stockMovementRepository;
	}

	@Transactional(readOnly = true)
	public List<SupplierDto> listSuppliers() {
		return supplierRepository.findAllByOrderByNameAsc().stream()
				.map(this::toSupplierDto)
				.toList();
	}

	@Transactional
	public SupplierDto createSupplier(CreateSupplierRequest request) {
		String code = request.code().trim().toUpperCase();
		if (supplierRepository.existsByCodeIgnoreCase(code)) {
			throw new BadRequestException("Supplier code already exists: " + code);
		}
		Supplier supplier = new Supplier();
		supplier.setCode(code);
		supplier.setName(request.name().trim());
		supplier.setContactPerson(request.contactPerson());
		supplier.setPhone(request.phone());
		supplier.setEmail(request.email());
		supplier.setAddress(request.address());
		supplier.setPaymentTerms(request.paymentTerms() != null ? request.paymentTerms() : "Net 30");
		supplier.setActive(true);
		return toSupplierDto(supplierRepository.save(supplier));
	}

	@Transactional(readOnly = true)
	public List<PurchaseOrderDto> listPurchaseOrders() {
		return purchaseOrderRepository.findAllWithDetails().stream()
				.map(this::toPurchaseOrderDto)
				.toList();
	}

	@Transactional
	public PurchaseOrderDto createPurchaseOrder(CreatePurchaseOrderRequest request, String actor) {
		Supplier supplier = supplierRepository.findById(request.supplierId())
				.orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + request.supplierId()));

		PurchaseOrder po = new PurchaseOrder();
		po.setPoNumber(generatePoNumber());
		po.setSupplier(supplier);
		po.setStatus(PurchaseOrderStatus.ORDERED);
		po.setOrderDate(LocalDate.now());
		po.setExpectedDate(request.expectedDate() != null ? request.expectedDate() : LocalDate.now().plusDays(7));
		po.setNotes(request.notes());
		po.setCreatedBy(actor);

		BigDecimal total = BigDecimal.ZERO;
		for (PurchaseOrderItemRequest itemReq : request.items()) {
			ProductVariant variant = variantRepository.findByIdWithProduct(itemReq.variantId())
					.orElseThrow(() -> new ResourceNotFoundException("Product variant not found: " + itemReq.variantId()));
			BigDecimal unitCost = itemReq.unitCost() != null ? itemReq.unitCost() : variant.getCostPrice();
			BigDecimal lineTotal = unitCost.multiply(BigDecimal.valueOf(itemReq.quantity()));

			PurchaseOrderItem item = new PurchaseOrderItem();
			item.setVariant(variant);
			item.setQuantity(itemReq.quantity());
			item.setUnitCost(unitCost);
			item.setLineTotal(lineTotal);
			po.addItem(item);

			total = total.add(lineTotal);
		}
		po.setTotalAmount(total);

		PurchaseOrder saved = purchaseOrderRepository.save(po);
		return toPurchaseOrderDto(purchaseOrderRepository.findByIdWithDetails(saved.getId()).orElse(saved));
	}

	@Transactional
	public PurchaseOrderDto receivePurchaseOrder(Long id, String actor) {
		PurchaseOrder po = purchaseOrderRepository.findByIdWithDetails(id)
				.orElseThrow(() -> new ResourceNotFoundException("Purchase order not found: " + id));
		if (po.getStatus() == PurchaseOrderStatus.RECEIVED) {
			throw new BadRequestException("Purchase order is already received: " + po.getPoNumber());
		}
		if (po.getStatus() == PurchaseOrderStatus.CANCELLED) {
			throw new BadRequestException("Cannot receive a cancelled purchase order: " + po.getPoNumber());
		}

		for (PurchaseOrderItem item : po.getItems()) {
			ProductVariant variant = item.getVariant();
			int updatedStock = variant.getStockQuantity() + item.getQuantity();
			variant.setStockQuantity(updatedStock);
			variant.setCostPrice(item.getUnitCost());
			variantRepository.save(variant);

			StockMovement movement = new StockMovement();
			movement.setVariant(variant);
			movement.setMovementType(StockMovementType.PURCHASE_IN);
			movement.setQuantityChange(item.getQuantity());
			movement.setBalanceAfter(updatedStock);
			movement.setReferenceCode(po.getPoNumber());
			movement.setNote("Stock received from " + po.getSupplier().getName());
			movement.setPerformedBy(actor);
			stockMovementRepository.save(movement);
		}

		po.setStatus(PurchaseOrderStatus.RECEIVED);
		po.setReceivedDate(LocalDate.now());
		purchaseOrderRepository.save(po);

		return toPurchaseOrderDto(po);
	}

	@Transactional
	public PurchaseOrderDto cancelPurchaseOrder(Long id) {
		PurchaseOrder po = purchaseOrderRepository.findByIdWithDetails(id)
				.orElseThrow(() -> new ResourceNotFoundException("Purchase order not found: " + id));
		if (po.getStatus() == PurchaseOrderStatus.RECEIVED) {
			throw new BadRequestException("Cannot cancel a received purchase order.");
		}
		po.setStatus(PurchaseOrderStatus.CANCELLED);
		purchaseOrderRepository.save(po);
		return toPurchaseOrderDto(po);
	}

	private String generatePoNumber() {
		long seq = purchaseOrderRepository.count() + 1;
		return "PO-%d-%04d".formatted(LocalDate.now().getYear(), seq);
	}

	private SupplierDto toSupplierDto(Supplier s) {
		return new SupplierDto(
				s.getId(),
				s.getCode(),
				s.getName(),
				s.getContactPerson(),
				s.getPhone(),
				s.getEmail(),
				s.getAddress(),
				s.getPaymentTerms(),
				s.isActive()
		);
	}

	private PurchaseOrderDto toPurchaseOrderDto(PurchaseOrder po) {
		List<PurchaseOrderItemDto> items = po.getItems().stream()
				.map(i -> new PurchaseOrderItemDto(
						i.getId(),
						i.getVariant().getId(),
						i.getVariant().getSku(),
						i.getVariant().getProduct().getName(),
						i.getVariant().getSize(),
						i.getVariant().getColor(),
						i.getQuantity(),
						i.getUnitCost(),
						i.getLineTotal()
				))
				.toList();

		return new PurchaseOrderDto(
				po.getId(),
				po.getPoNumber(),
				po.getSupplier().getId(),
				po.getSupplier().getName(),
				po.getStatus().name(),
				po.getOrderDate(),
				po.getExpectedDate(),
				po.getReceivedDate(),
				po.getTotalAmount(),
				po.getNotes(),
				po.getCreatedBy(),
				items
		);
	}
}
