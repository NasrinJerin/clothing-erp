package com.clothing.erp.repository;

import com.clothing.erp.entity.ProductVariant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {

	boolean existsBySkuIgnoreCase(String sku);

	Optional<ProductVariant> findBySkuIgnoreCase(String sku);

	@Query("SELECT v FROM ProductVariant v JOIN FETCH v.product p JOIN FETCH p.category ORDER BY p.name ASC, v.size ASC")
	List<ProductVariant> findAllWithProduct();

	@Query("SELECT v FROM ProductVariant v JOIN FETCH v.product p JOIN FETCH p.category WHERE v.stockQuantity <= v.reorderLevel ORDER BY v.stockQuantity ASC")
	List<ProductVariant> findLowStockVariants();

	@Query("SELECT v FROM ProductVariant v JOIN FETCH v.product p JOIN FETCH p.category WHERE v.id = :id")
	Optional<ProductVariant> findByIdWithProduct(Long id);
}
