package com.clothing.erp.repository;

import com.clothing.erp.entity.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {
	boolean existsByCodeIgnoreCase(String code);
	Optional<Customer> findFirstByPhone(String phone);
	List<Customer> findAllByOrderByNameAsc();
}
