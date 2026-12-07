package com.clothing.erp.controller;

import com.clothing.erp.dto.ProcurementDtos.CreatePurchaseOrderRequest;
import com.clothing.erp.dto.ProcurementDtos.CreateSupplierRequest;
import com.clothing.erp.dto.ProcurementDtos.PurchaseOrderDto;
import com.clothing.erp.dto.ProcurementDtos.SupplierDto;
import com.clothing.erp.service.ProcurementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ProcurementController {

	private final ProcurementService procurementService;

	public ProcurementController(ProcurementService procurementService) {
		this.procurementService = procurementService;
	}

	@GetMapping("/suppliers")
	public List<SupplierDto> listSuppliers() {
		return procurementService.listSuppliers();
	}

	@PostMapping("/suppliers")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public SupplierDto createSupplier(@Valid @RequestBody CreateSupplierRequest request) {
		return procurementService.createSupplier(request);
	}

	@GetMapping("/purchase-orders")
	public List<PurchaseOrderDto> listPurchaseOrders() {
		return procurementService.listPurchaseOrders();
	}

	@PostMapping("/purchase-orders")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public PurchaseOrderDto createPurchaseOrder(@Valid @RequestBody CreatePurchaseOrderRequest request,
	                                            Authentication auth) {
		return procurementService.createPurchaseOrder(request, auth.getName());
	}

	@PatchMapping("/purchase-orders/{id}/receive")
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public PurchaseOrderDto receivePurchaseOrder(@PathVariable Long id, Authentication auth) {
		return procurementService.receivePurchaseOrder(id, auth.getName());
	}

	@PatchMapping("/purchase-orders/{id}/cancel")
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public PurchaseOrderDto cancelPurchaseOrder(@PathVariable Long id) {
		return procurementService.cancelPurchaseOrder(id);
	}
}
