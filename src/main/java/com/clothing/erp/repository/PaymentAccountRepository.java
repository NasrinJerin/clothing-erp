package com.clothing.erp.repository;

import com.clothing.erp.entity.PaymentAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentAccountRepository extends JpaRepository<PaymentAccount, Long> {
	List<PaymentAccount> findAllByOrderByAccountTypeAscProviderNameAsc();
	List<PaymentAccount> findByActiveTrueOrderByAccountTypeAscProviderNameAsc();
}
