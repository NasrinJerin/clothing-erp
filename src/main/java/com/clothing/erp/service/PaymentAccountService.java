package com.clothing.erp.service;

import com.clothing.erp.dto.PaymentAccountDtos.PaymentAccountDto;
import com.clothing.erp.dto.PaymentAccountDtos.SavePaymentAccountRequest;
import com.clothing.erp.entity.PaymentAccount;
import com.clothing.erp.exception.ResourceNotFoundException;
import com.clothing.erp.repository.PaymentAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class PaymentAccountService {

	private final PaymentAccountRepository repository;

	public PaymentAccountService(PaymentAccountRepository repository) {
		this.repository = repository;
	}

	@Transactional(readOnly = true)
	public List<PaymentAccountDto> listAll() {
		return repository.findAllByOrderByAccountTypeAscProviderNameAsc().stream()
				.map(this::toDto)
				.toList();
	}

	@Transactional(readOnly = true)
	public List<PaymentAccountDto> listActive() {
		return repository.findByActiveTrueOrderByAccountTypeAscProviderNameAsc().stream()
				.map(this::toDto)
				.toList();
	}

	@Transactional
	public PaymentAccountDto create(SavePaymentAccountRequest request) {
		PaymentAccount acc = new PaymentAccount();
		applyFields(acc, request);
		acc.setActive(request.active() == null || request.active());
		return toDto(repository.save(acc));
	}

	@Transactional
	public PaymentAccountDto update(Long id, SavePaymentAccountRequest request) {
		PaymentAccount acc = repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Payment account not found: " + id));
		applyFields(acc, request);
		if (request.active() != null) {
			acc.setActive(request.active());
		}
		return toDto(repository.save(acc));
	}

	@Transactional
	public PaymentAccountDto updateStatus(Long id, boolean active) {
		PaymentAccount acc = repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Payment account not found: " + id));
		acc.setActive(active);
		return toDto(repository.save(acc));
	}

	@Transactional
	public void delete(Long id) {
		if (!repository.existsById(id)) {
			throw new ResourceNotFoundException("Payment account not found: " + id);
		}
		repository.deleteById(id);
	}

	private void applyFields(PaymentAccount acc, SavePaymentAccountRequest request) {
		acc.setAccountType(request.accountType());
		acc.setProviderName(request.providerName().trim());
		acc.setAccountName(request.accountName().trim());
		acc.setAccountNumber(request.accountNumber().trim());
		acc.setBranchOrRouting(request.branchOrRouting() != null ? request.branchOrRouting().trim() : null);
		acc.setInstructions(request.instructions() != null ? request.instructions().trim() : null);
	}

	public PaymentAccountDto toDto(PaymentAccount a) {
		return new PaymentAccountDto(
				a.getId(),
				a.getAccountType().name(),
				a.getProviderName(),
				a.getAccountName(),
				a.getAccountNumber(),
				a.getBranchOrRouting(),
				a.getInstructions(),
				a.isActive()
		);
	}
}
