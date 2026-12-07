package com.clothing.erp.controller;

import com.clothing.erp.dto.PaymentAccountDtos.PaymentAccountDto;
import com.clothing.erp.dto.PaymentAccountDtos.SavePaymentAccountRequest;
import com.clothing.erp.dto.PaymentAccountDtos.UpdateAccountStatusRequest;
import com.clothing.erp.service.PaymentAccountService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/payment-accounts")
public class PaymentAccountController {

	private final PaymentAccountService paymentAccountService;

	public PaymentAccountController(PaymentAccountService paymentAccountService) {
		this.paymentAccountService = paymentAccountService;
	}

	@GetMapping
	public List<PaymentAccountDto> listAll() {
		return paymentAccountService.listAll();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public PaymentAccountDto create(@Valid @RequestBody SavePaymentAccountRequest request) {
		return paymentAccountService.create(request);
	}

	@PutMapping("/{id}")
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public PaymentAccountDto update(@PathVariable Long id, @Valid @RequestBody SavePaymentAccountRequest request) {
		return paymentAccountService.update(id, request);
	}

	@PatchMapping("/{id}/status")
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public PaymentAccountDto updateStatus(@PathVariable Long id, @RequestBody UpdateAccountStatusRequest request) {
		return paymentAccountService.updateStatus(id, request.active());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@PreAuthorize("hasRole('ADMIN')")
	public void delete(@PathVariable Long id) {
		paymentAccountService.delete(id);
	}
}
