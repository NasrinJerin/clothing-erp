package com.clothing.erp.controller;

import com.clothing.erp.dto.CatalogDtos.VariantDto;
import com.clothing.erp.dto.InventoryDtos.StockAdjustmentRequest;
import com.clothing.erp.dto.InventoryDtos.StockMovementDto;
import com.clothing.erp.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

	private final InventoryService inventoryService;

	public InventoryController(InventoryService inventoryService) {
		this.inventoryService = inventoryService;
	}

	@GetMapping
	public List<VariantDto> listInventory(@RequestParam(defaultValue = "false") boolean lowStockOnly) {
		return inventoryService.listInventory(lowStockOnly);
	}

	@GetMapping("/movements")
	public List<StockMovementDto> listMovements() {
		return inventoryService.listMovements();
	}

	@PostMapping("/adjust")
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public VariantDto adjustStock(@Valid @RequestBody StockAdjustmentRequest request, Authentication auth) {
		return inventoryService.adjustStock(request, auth.getName());
	}
}
