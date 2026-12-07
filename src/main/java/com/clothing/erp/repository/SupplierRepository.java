package com.clothing.erp.repository;

import com.clothing.erp.entity.Supplier;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {
	boolean existsByCodeIgnoreCase(String code);
	List<Supplier> findAllByOrderByNameAsc();
}
