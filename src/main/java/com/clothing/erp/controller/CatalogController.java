package com.clothing.erp.controller;

import com.clothing.erp.dto.CatalogDtos.CategoryDto;
import com.clothing.erp.dto.CatalogDtos.CreateCategoryRequest;
import com.clothing.erp.dto.CatalogDtos.CreateProductRequest;
import com.clothing.erp.dto.CatalogDtos.CreateVariantRequest;
import com.clothing.erp.dto.CatalogDtos.PricingRuleDto;
import com.clothing.erp.dto.CatalogDtos.ProductDto;
import com.clothing.erp.dto.CatalogDtos.UpdateProductRequest;
import com.clothing.erp.dto.CatalogDtos.UpdateVariantRequest;
import com.clothing.erp.dto.CatalogDtos.VariantDto;
import com.clothing.erp.service.CatalogService;
import com.clothing.erp.service.FileStorageService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class CatalogController {

	private final CatalogService catalogService;
	private final FileStorageService fileStorageService;

	public CatalogController(CatalogService catalogService, FileStorageService fileStorageService) {
		this.catalogService = catalogService;
		this.fileStorageService = fileStorageService;
	}

	@GetMapping("/categories")
	public List<CategoryDto> listCategories() {
		return catalogService.listCategories();
	}

	@PostMapping("/categories")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public CategoryDto createCategory(@Valid @RequestBody CreateCategoryRequest request) {
		return catalogService.createCategory(request);
	}

	@GetMapping("/products")
	public List<ProductDto> listProducts() {
		return catalogService.listProducts();
	}

	@GetMapping("/products/next-style-code")
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public Map<String, String> nextStyleCode() {
		return Map.of("styleCode", catalogService.generateNextStyleCode());
	}

	@GetMapping("/products/{id}")
	public ProductDto getProduct(@PathVariable Long id) {
		return catalogService.getProduct(id);
	}

	@PostMapping("/products")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public ProductDto createProduct(@Valid @RequestBody CreateProductRequest request, Authentication auth) {
		return catalogService.createProduct(request, auth.getName());
	}

	@PutMapping("/products/{productId}")
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public ProductDto updateProduct(@PathVariable Long productId, @Valid @RequestBody UpdateProductRequest request) {
		return catalogService.updateProduct(productId, request);
	}

	@PutMapping("/products/variants/{variantId}")
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public VariantDto updateVariant(@PathVariable Long variantId, @Valid @RequestBody UpdateVariantRequest request) {
		return catalogService.updateVariant(variantId, request);
	}

	@PostMapping(value = "/products/upload-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public Map<String, String> uploadProductImage(@RequestParam("file") MultipartFile file) {
		String imageUrl = fileStorageService.storeProductImage(file);
		return Map.of("imageUrl", imageUrl);
	}

	@PostMapping(value = "/products/{productId}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public ProductDto updateProductImage(@PathVariable Long productId, @RequestParam("file") MultipartFile file) {
		String imageUrl = fileStorageService.storeProductImage(file);
		return catalogService.updateProductImage(productId, imageUrl);
	}

	@PostMapping("/products/{productId}/variants")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public VariantDto addVariant(@PathVariable Long productId,
	                             @Valid @RequestBody CreateVariantRequest request,
	                             Authentication auth) {
		return catalogService.addVariant(productId, request, auth.getName());
	}

	@GetMapping("/pricing-rules")
	public PricingRuleDto getPricingRules() {
		return catalogService.getPricingRule();
	}

	@PutMapping("/pricing-rules")
	@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
	public PricingRuleDto updatePricingRules(@Valid @RequestBody PricingRuleDto request) {
		return catalogService.updatePricingRule(request);
	}
}
