package com.clothing.erp.controller;

import com.clothing.erp.dto.SalesDtos.CreateCustomerRequest;
import com.clothing.erp.dto.SalesDtos.CreateSalesOrderRequest;
import com.clothing.erp.dto.SalesDtos.CustomerDto;
import com.clothing.erp.dto.SalesDtos.SalesOrderDto;
import com.clothing.erp.dto.SalesDtos.UpdateOrderStatusRequest;
import com.clothing.erp.dto.SalesDtos.UpdatePaymentStatusRequest;
import com.clothing.erp.service.SalesService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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
public class SalesController {

	private final SalesService salesService;

	public SalesController(SalesService salesService) {
		this.salesService = salesService;
	}

	@GetMapping("/customers")
	public List<CustomerDto> listCustomers() {
		return salesService.listCustomers();
	}

	@PostMapping("/customers")
	@ResponseStatus(HttpStatus.CREATED)
	public CustomerDto createCustomer(@Valid @RequestBody CreateCustomerRequest request) {
		return salesService.createCustomer(request);
	}

	@GetMapping("/sales-orders")
	public List<SalesOrderDto> listSalesOrders() {
		return salesService.listSalesOrders();
	}

	@GetMapping("/sales-orders/{id}")
	public SalesOrderDto getSalesOrder(@PathVariable Long id) {
		return salesService.getSalesOrder(id);
	}

	@PostMapping("/sales-orders")
	@ResponseStatus(HttpStatus.CREATED)
	public SalesOrderDto createSalesOrder(@Valid @RequestBody CreateSalesOrderRequest request, Authentication auth) {
		return salesService.createSalesOrder(request, auth.getName());
	}

	@PatchMapping("/sales-orders/{id}/payment")
	public SalesOrderDto updatePaymentStatus(@PathVariable Long id,
	                                         @Valid @RequestBody UpdatePaymentStatusRequest request) {
		return salesService.updatePaymentStatus(id, request.paymentStatus());
	}

	@PatchMapping("/sales-orders/{id}/status")
	public SalesOrderDto updateOrderStatus(@PathVariable Long id,
	                                       @Valid @RequestBody UpdateOrderStatusRequest request,
	                                       Authentication auth) {
		return salesService.updateOrderStatus(id, request.status(), auth.getName());
	}

	@PatchMapping("/sales-orders/{id}/cancel")
	public SalesOrderDto cancelSalesOrder(@PathVariable Long id, Authentication auth) {
		return salesService.cancelSalesOrder(id, auth.getName());
	}
}
