package com.clothing.erp.repository;

import com.clothing.erp.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

	boolean existsByStyleCodeIgnoreCase(String styleCode);

	@Query("SELECT DISTINCT p FROM Product p LEFT JOIN FETCH p.category LEFT JOIN FETCH p.variants ORDER BY p.id DESC")
	List<Product> findAllWithDetails();

	@Query("SELECT p FROM Product p LEFT JOIN FETCH p.category LEFT JOIN FETCH p.variants WHERE p.id = :id")
	Optional<Product> findByIdWithDetails(Long id);

	@Query("SELECT COALESCE(MAX(p.id), 0) FROM Product p")
	long findMaxId();
}
