package com.clothing.erp.dto;

import com.clothing.erp.entity.PaymentAccountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public final class PaymentAccountDtos {

	private PaymentAccountDtos() {
	}

	public record PaymentAccountDto(
			Long id,
			String accountType,
			String providerName,
			String accountName,
			String accountNumber,
			String branchOrRouting,
			String instructions,
			boolean active
	) {
	}

	public record SavePaymentAccountRequest(
			@NotNull(message = "Account type is required (MFS, BANK, or MERCHANT)") PaymentAccountType accountType,
			@NotBlank(message = "Provider / Bank name is required") String providerName,
			@NotBlank(message = "Account holder / Merchant name is required") String accountName,
			@NotBlank(message = "Account / Merchant number is required") String accountNumber,
			String branchOrRouting,
			String instructions,
			Boolean active
	) {
	}

	public record UpdateAccountStatusRequest(boolean active) {
	}
}
