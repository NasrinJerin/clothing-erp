package com.clothing.erp.service;

import com.clothing.erp.dto.CatalogDtos.VariantDto;
import com.clothing.erp.dto.InventoryDtos.StockAdjustmentRequest;
import com.clothing.erp.dto.InventoryDtos.StockMovementDto;
import com.clothing.erp.entity.ProductVariant;
import com.clothing.erp.entity.StockMovement;
import com.clothing.erp.entity.StockMovementType;
import com.clothing.erp.exception.BadRequestException;
import com.clothing.erp.exception.ResourceNotFoundException;
import com.clothing.erp.repository.ProductVariantRepository;
import com.clothing.erp.repository.StockMovementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class InventoryService {

	private final ProductVariantRepository variantRepository;
	private final StockMovementRepository movementRepository;
	private final CatalogService catalogService;

	public InventoryService(ProductVariantRepository variantRepository,
	                        StockMovementRepository movementRepository,
	                        CatalogService catalogService) {
		this.variantRepository = variantRepository;
		this.movementRepository = movementRepository;
		this.catalogService = catalogService;
	}

	@Transactional(readOnly = true)
	public List<VariantDto> listInventory(boolean lowStockOnly) {
		List<ProductVariant> variants = lowStockOnly
				? variantRepository.findLowStockVariants()
				: variantRepository.findAllWithProduct();
		return variants.stream().map(catalogService::toVariantDto).toList();
	}

	@Transactional(readOnly = true)
	public List<StockMovementDto> listMovements() {
		return movementRepository.findAllWithDetails().stream()
				.map(this::toMovementDto)
				.toList();
	}

	@Transactional
	public VariantDto adjustStock(StockAdjustmentRequest request, String actor) {
		if (request.quantityChange() == 0) {
			throw new BadRequestException("Quantity change cannot be zero.");
		}
		ProductVariant variant = variantRepository.findByIdWithProduct(request.variantId())
				.orElseThrow(() -> new ResourceNotFoundException("Product variant not found: " + request.variantId()));

		int updatedQty = variant.getStockQuantity() + request.quantityChange();
		if (updatedQty < 0) {
			throw new BadRequestException("Insufficient stock for SKU " + variant.getSku()
					+ ". Available: " + variant.getStockQuantity());
		}

		variant.setStockQuantity(updatedQty);
		variantRepository.save(variant);

		StockMovement movement = new StockMovement();
		movement.setVariant(variant);
		movement.setMovementType(StockMovementType.ADJUSTMENT);
		movement.setQuantityChange(request.quantityChange());
		movement.setBalanceAfter(updatedQty);
		movement.setReferenceCode("ADJ-" + System.currentTimeMillis() % 100000);
		movement.setNote(request.note().trim());
		movement.setPerformedBy(actor);
		movementRepository.save(movement);

		return catalogService.toVariantDto(variant);
	}

	private StockMovementDto toMovementDto(StockMovement m) {
		ProductVariant v = m.getVariant();
		return new StockMovementDto(
				m.getId(),
				v.getId(),
				v.getSku(),
				v.getProduct().getName(),
				v.getSize(),
				v.getColor(),
				m.getMovementType().name(),
				m.getQuantityChange(),
				m.getBalanceAfter(),
				m.getReferenceCode(),
				m.getNote(),
				m.getPerformedBy(),
				m.getCreatedAt()
		);
	}
}
