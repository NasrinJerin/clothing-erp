package com.clothing.erp.controller;

import com.clothing.erp.dto.PaymentAccountDtos.PaymentAccountDto;
import com.clothing.erp.dto.SalesDtos.SalesOrderDto;
import com.clothing.erp.dto.StorefrontDtos.StorefrontCatalogResponse;
import com.clothing.erp.dto.StorefrontDtos.StorefrontOrderRequest;
import com.clothing.erp.service.StorefrontService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/storefront")
public class StorefrontController {

	private final StorefrontService storefrontService;

	public StorefrontController(StorefrontService storefrontService) {
		this.storefrontService = storefrontService;
	}

	@GetMapping("/catalog")
	public StorefrontCatalogResponse getCatalog() {
		return storefrontService.getCatalog();
	}

	@GetMapping("/payment-accounts")
	public List<PaymentAccountDto> getPaymentAccounts() {
		return storefrontService.getActivePaymentAccounts();
	}

	@PostMapping("/orders")
	@ResponseStatus(HttpStatus.CREATED)
	public SalesOrderDto placeOrder(@Valid @RequestBody StorefrontOrderRequest request, Authentication auth) {
		if (auth != null && auth.isAuthenticated()) {
			boolean isInternalStaff = auth.getAuthorities().stream()
					.anyMatch(a -> {
						String role = a.getAuthority();
						return "ROLE_ADMIN".equals(role) || "ROLE_MANAGER".equals(role) || "ROLE_STAFF".equals(role);
					});
			if (isInternalStaff) {
				throw new AccessDeniedException("Admin, Manager, and Staff accounts cannot place orders from the client storefront.");
			}
		}
		return storefrontService.placeClientOrder(request);
	}

	@GetMapping("/orders/track")
	public SalesOrderDto trackOrder(@RequestParam String invoiceNumber, @RequestParam String phone) {
		return storefrontService.trackOrder(invoiceNumber, phone);
	}

	@GetMapping("/my-orders")
	public List<SalesOrderDto> getMyOrders(Authentication auth) {
		return storefrontService.getMyOrders(auth.getName());
	}
}
