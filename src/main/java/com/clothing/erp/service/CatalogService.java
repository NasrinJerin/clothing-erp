package com.clothing.erp.service;

import com.clothing.erp.dto.CatalogDtos.CategoryDto;
import com.clothing.erp.dto.CatalogDtos.CreateCategoryRequest;
import com.clothing.erp.dto.CatalogDtos.CreateProductRequest;
import com.clothing.erp.dto.CatalogDtos.CreateVariantRequest;
import com.clothing.erp.dto.CatalogDtos.PricingRuleDto;
import com.clothing.erp.dto.CatalogDtos.ProductDto;
import com.clothing.erp.dto.CatalogDtos.UpdateProductRequest;
import com.clothing.erp.dto.CatalogDtos.UpdateVariantRequest;
import com.clothing.erp.dto.CatalogDtos.VariantDto;
import com.clothing.erp.entity.Category;
import com.clothing.erp.entity.PricingRule;
import com.clothing.erp.entity.Product;
import com.clothing.erp.entity.ProductVariant;
import com.clothing.erp.entity.StockMovement;
import com.clothing.erp.entity.StockMovementType;
import com.clothing.erp.exception.BadRequestException;
import com.clothing.erp.exception.ResourceNotFoundException;
import com.clothing.erp.repository.CategoryRepository;
import com.clothing.erp.repository.PricingRuleRepository;
import com.clothing.erp.repository.ProductRepository;
import com.clothing.erp.repository.ProductVariantRepository;
import com.clothing.erp.repository.StockMovementRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class CatalogService {

	private final CategoryRepository categoryRepository;
	private final ProductRepository productRepository;
	private final ProductVariantRepository variantRepository;
	private final StockMovementRepository stockMovementRepository;
	private final PricingRuleRepository pricingRuleRepository;

	@Value("${erp.pricing.wholesale-markup-percent:50}")
	private BigDecimal defaultWholesaleMarkup;

	@Value("${erp.pricing.retail-markup-percent:100}")
	private BigDecimal defaultRetailMarkup;

	public CatalogService(CategoryRepository categoryRepository,
	                      ProductRepository productRepository,
	                      ProductVariantRepository variantRepository,
	                      StockMovementRepository stockMovementRepository,
	                      PricingRuleRepository pricingRuleRepository) {
		this.categoryRepository = categoryRepository;
		this.productRepository = productRepository;
		this.variantRepository = variantRepository;
		this.stockMovementRepository = stockMovementRepository;
		this.pricingRuleRepository = pricingRuleRepository;
	}

	@Transactional(readOnly = true)
	public PricingRuleDto getPricingRule() {
		return pricingRuleRepository.findById(1L)
				.map(r -> new PricingRuleDto(r.getWholesaleMarkupPercent(), r.getRetailMarkupPercent()))
				.orElseGet(() -> new PricingRuleDto(defaultWholesaleMarkup, defaultRetailMarkup));
	}

	@Transactional
	public PricingRuleDto updatePricingRule(PricingRuleDto request) {
		PricingRule rule = pricingRuleRepository.findById(1L).orElseGet(PricingRule::new);
		rule.setId(1L);
		rule.setWholesaleMarkupPercent(request.wholesaleMarkupPercent().setScale(2, RoundingMode.HALF_UP));
		rule.setRetailMarkupPercent(request.retailMarkupPercent().setScale(2, RoundingMode.HALF_UP));
		PricingRule saved = pricingRuleRepository.save(rule);
		return new PricingRuleDto(saved.getWholesaleMarkupPercent(), saved.getRetailMarkupPercent());
	}

	private BigDecimal applyMarkup(BigDecimal costPrice, BigDecimal markupPercent) {
		BigDecimal multiplier = BigDecimal.ONE.add(
				markupPercent.divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)
		);
		return costPrice.multiply(multiplier).setScale(2, RoundingMode.HALF_UP);
	}

	@Transactional(readOnly = true)
	public List<CategoryDto> listCategories() {
		return categoryRepository.findAll(Sort.by(Sort.Direction.ASC, "name")).stream()
				.map(this::toCategoryDto)
				.toList();
	}

	@Transactional
	public CategoryDto createCategory(CreateCategoryRequest request) {
		String code = request.code().trim().toUpperCase();
		String name = request.name().trim();
		if (categoryRepository.existsByCodeIgnoreCase(code)) {
			throw new BadRequestException("Category code already exists: " + code);
		}
		if (categoryRepository.existsByNameIgnoreCase(name)) {
			throw new BadRequestException("Category name already exists: " + name);
		}
		Category category = new Category();
		category.setCode(code);
		category.setName(name);
		category.setDescription(request.description());
		return toCategoryDto(categoryRepository.save(category));
	}

	@Transactional(readOnly = true)
	public List<ProductDto> listProducts() {
		return productRepository.findAllWithDetails().stream()
				.map(this::toProductDto)
				.toList();
	}

	@Transactional(readOnly = true)
	public ProductDto getProduct(Long id) {
		Product product = productRepository.findByIdWithDetails(id)
				.orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
		return toProductDto(product);
	}

	@Transactional(readOnly = true)
	public String generateNextStyleCode() {
		long nextSerial = Math.max(productRepository.findMaxId(), productRepository.count()) + 1;
		String candidate = "STY-%04d".formatted(nextSerial);
		while (productRepository.existsByStyleCodeIgnoreCase(candidate)) {
			nextSerial++;
			candidate = "STY-%04d".formatted(nextSerial);
		}
		return candidate;
	}

	@Transactional
	public ProductDto createProduct(CreateProductRequest request, String actor) {
		String styleCode = (request.styleCode() == null || request.styleCode().isBlank())
				? generateNextStyleCode()
				: request.styleCode().trim().toUpperCase();
		if (productRepository.existsByStyleCodeIgnoreCase(styleCode)) {
			throw new BadRequestException("Style code already exists: " + styleCode);
		}
		Category category = categoryRepository.findById(request.categoryId())
				.orElseThrow(() -> new ResourceNotFoundException("Category not found: " + request.categoryId()));

		Product product = new Product();
		product.setStyleCode(styleCode);
		product.setName(request.name().trim());
		product.setBrand(request.brand());
		product.setCategory(category);
		product.setSeason(request.season());
		product.setFabric(request.fabric());
		product.setDescription(request.description());
		product.setImageUrl(request.imageUrl() != null && !request.imageUrl().isBlank() ? request.imageUrl().trim() : null);
		product.setActive(true);

		Product saved = productRepository.save(product);

		if (request.variants() != null) {
			for (CreateVariantRequest variantReq : request.variants()) {
				addVariantInternal(saved, variantReq, actor);
			}
		}

		return toProductDto(productRepository.findByIdWithDetails(saved.getId()).orElse(saved));
	}

	@Transactional
	public ProductDto updateProductImage(Long productId, String imageUrl) {
		Product product = productRepository.findByIdWithDetails(productId)
				.orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
		product.setImageUrl(imageUrl != null && !imageUrl.isBlank() ? imageUrl.trim() : null);
		productRepository.save(product);
		return toProductDto(product);
	}

	@Transactional
	public ProductDto updateProduct(Long productId, UpdateProductRequest request) {
		Product product = productRepository.findByIdWithDetails(productId)
				.orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
		Category category = categoryRepository.findById(request.categoryId())
				.orElseThrow(() -> new ResourceNotFoundException("Category not found: " + request.categoryId()));

		product.setName(request.name().trim());
		product.setBrand(request.brand());
		product.setCategory(category);
		product.setSeason(request.season());
		product.setFabric(request.fabric());
		product.setDescription(request.description());
		if (request.active() != null) {
			product.setActive(request.active());
		}

		productRepository.save(product);
		return toProductDto(productRepository.findByIdWithDetails(productId).orElse(product));
	}

	@Transactional
	public VariantDto updateVariant(Long variantId, UpdateVariantRequest request) {
		ProductVariant variant = variantRepository.findByIdWithProduct(variantId)
				.orElseThrow(() -> new ResourceNotFoundException("Product variant not found: " + variantId));

		PricingRuleDto rule = getPricingRule();
		BigDecimal cost = request.costPrice().setScale(2, RoundingMode.HALF_UP);
		BigDecimal wholesale = request.wholesalePrice() != null
				? request.wholesalePrice().setScale(2, RoundingMode.HALF_UP)
				: applyMarkup(cost, rule.wholesaleMarkupPercent());
		BigDecimal retail = request.retailPrice() != null
				? request.retailPrice().setScale(2, RoundingMode.HALF_UP)
				: applyMarkup(cost, rule.retailMarkupPercent());

		variant.setSize(request.size().trim().toUpperCase());
		variant.setColor(request.color().trim());
		variant.setBarcode(request.barcode());
		variant.setCostPrice(cost);
		variant.setWholesalePrice(wholesale);
		variant.setRetailPrice(retail);
		variant.setReorderLevel(request.reorderLevel());

		variantRepository.save(variant);
		return toVariantDto(variant);
	}

	@Transactional
	public VariantDto addVariant(Long productId, CreateVariantRequest request, String actor) {
		Product product = productRepository.findByIdWithDetails(productId)
				.orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
		ProductVariant variant = addVariantInternal(product, request, actor);
		return toVariantDto(variant);
	}

	private ProductVariant addVariantInternal(Product product, CreateVariantRequest request, String actor) {
		String sku = request.sku().trim().toUpperCase();
		if (variantRepository.existsBySkuIgnoreCase(sku)) {
			throw new BadRequestException("SKU already exists: " + sku);
		}
		PricingRuleDto rule = getPricingRule();
		BigDecimal cost = request.costPrice().setScale(2, RoundingMode.HALF_UP);
		BigDecimal wholesale = request.wholesalePrice() != null
				? request.wholesalePrice().setScale(2, RoundingMode.HALF_UP)
				: applyMarkup(cost, rule.wholesaleMarkupPercent());
		BigDecimal retail = request.retailPrice() != null
				? request.retailPrice().setScale(2, RoundingMode.HALF_UP)
				: applyMarkup(cost, rule.retailMarkupPercent());

		ProductVariant variant = new ProductVariant();
		variant.setProduct(product);
		variant.setSku(sku);
		variant.setSize(request.size().trim().toUpperCase());
		variant.setColor(request.color().trim());
		variant.setBarcode(request.barcode());
		variant.setCostPrice(cost);
		variant.setWholesalePrice(wholesale);
		variant.setRetailPrice(retail);
		variant.setStockQuantity(request.stockQuantity());
		variant.setReorderLevel(request.reorderLevel());

		ProductVariant saved = variantRepository.save(variant);
		product.getVariants().add(saved);

		if (saved.getStockQuantity() > 0) {
			StockMovement movement = new StockMovement();
			movement.setVariant(saved);
			movement.setMovementType(StockMovementType.ADJUSTMENT);
			movement.setQuantityChange(saved.getStockQuantity());
			movement.setBalanceAfter(saved.getStockQuantity());
			movement.setReferenceCode("OPENING-" + saved.getSku());
			movement.setNote("Initial opening stock");
			movement.setPerformedBy(actor);
			stockMovementRepository.save(movement);
		}
		return saved;
	}

	public CategoryDto toCategoryDto(Category c) {
		return new CategoryDto(c.getId(), c.getCode(), c.getName(), c.getDescription());
	}

	public VariantDto toVariantDto(ProductVariant v) {
		Product p = v.getProduct();
		return new VariantDto(
				v.getId(),
				p.getId(),
				p.getName(),
				p.getStyleCode(),
				p.getCategory().getName(),
				v.getSku(),
				v.getSize(),
				v.getColor(),
				v.getBarcode(),
				v.getCostPrice(),
				v.getWholesalePrice(),
				v.getRetailPrice(),
				v.getStockQuantity(),
				v.getReorderLevel(),
				v.getStockQuantity() <= v.getReorderLevel()
		);
	}

	public ProductDto toProductDto(Product p) {
		List<VariantDto> variants = p.getVariants().stream()
				.map(this::toVariantDto)
				.toList();
		int totalStock = variants.stream().mapToInt(VariantDto::stockQuantity).sum();
		return new ProductDto(
				p.getId(),
				p.getStyleCode(),
				p.getName(),
				p.getBrand(),
				p.getCategory().getId(),
				p.getCategory().getName(),
				p.getSeason(),
				p.getFabric(),
				p.getDescription(),
				p.getImageUrl(),
				p.isActive(),
				totalStock,
				p.getCreatedAt(),
				variants
		);
	}
}
