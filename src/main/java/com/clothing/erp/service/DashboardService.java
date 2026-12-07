package com.clothing.erp.service;

import com.clothing.erp.dto.CatalogDtos.VariantDto;
import com.clothing.erp.dto.DashboardDtos.DashboardSummaryDto;
import com.clothing.erp.dto.SalesDtos.SalesOrderDto;
import com.clothing.erp.entity.CustomerType;
import com.clothing.erp.entity.PaymentStatus;
import com.clothing.erp.entity.ProductVariant;
import com.clothing.erp.entity.PurchaseOrderStatus;
import com.clothing.erp.entity.SalesOrder;
import com.clothing.erp.entity.SalesOrderStatus;
import com.clothing.erp.repository.ProductRepository;
import com.clothing.erp.repository.ProductVariantRepository;
import com.clothing.erp.repository.PurchaseOrderRepository;
import com.clothing.erp.repository.SalesOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class DashboardService {

	private final ProductRepository productRepository;
	private final ProductVariantRepository variantRepository;
	private final PurchaseOrderRepository purchaseOrderRepository;
	private final SalesOrderRepository salesOrderRepository;
	private final CatalogService catalogService;
	private final SalesService salesService;

	public DashboardService(ProductRepository productRepository,
	                        ProductVariantRepository variantRepository,
	                        PurchaseOrderRepository purchaseOrderRepository,
	                        SalesOrderRepository salesOrderRepository,
	                        CatalogService catalogService,
	                        SalesService salesService) {
		this.productRepository = productRepository;
		this.variantRepository = variantRepository;
		this.purchaseOrderRepository = purchaseOrderRepository;
		this.salesOrderRepository = salesOrderRepository;
		this.catalogService = catalogService;
		this.salesService = salesService;
	}

	@Transactional(readOnly = true)
	public DashboardSummaryDto getSummary() {
		long totalProducts = productRepository.count();
		List<ProductVariant> variants = variantRepository.findAllWithProduct();
		long totalVariants = variants.size();
		long totalUnits = variants.stream().mapToLong(ProductVariant::getStockQuantity).sum();

		BigDecimal costValue = variants.stream()
				.map(v -> v.getCostPrice().multiply(BigDecimal.valueOf(v.getStockQuantity())))
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		BigDecimal retailValue = variants.stream()
				.map(v -> v.getRetailPrice().multiply(BigDecimal.valueOf(v.getStockQuantity())))
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		List<VariantDto> lowStockItems = variants.stream()
				.filter(v -> v.getStockQuantity() <= v.getReorderLevel())
				.map(catalogService::toVariantDto)
				.toList();

		long pendingPOs = purchaseOrderRepository.countByStatus(PurchaseOrderStatus.ORDERED)
				+ purchaseOrderRepository.countByStatus(PurchaseOrderStatus.DRAFT);

		List<SalesOrder> allOrders = salesOrderRepository.findAllWithDetails();
		List<SalesOrder> activeOrders = allOrders.stream()
				.filter(o -> o.getStatus() != SalesOrderStatus.CANCELLED)
				.toList();

		BigDecimal totalRevenue = activeOrders.stream()
				.map(SalesOrder::getTotalAmount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		BigDecimal retailRevenue = activeOrders.stream()
				.filter(o -> o.getChannel() == CustomerType.RETAIL)
				.map(SalesOrder::getTotalAmount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		BigDecimal wholesaleRevenue = activeOrders.stream()
				.filter(o -> o.getChannel() == CustomerType.WHOLESALE)
				.map(SalesOrder::getTotalAmount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		BigDecimal unpaidReceivables = activeOrders.stream()
				.filter(o -> o.getPaymentStatus() != PaymentStatus.PAID)
				.map(SalesOrder::getTotalAmount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		List<SalesOrderDto> recentOrders = allOrders.stream()
				.limit(6)
				.map(salesService::toSalesOrderDto)
				.toList();

		return new DashboardSummaryDto(
				totalProducts,
				totalVariants,
				totalUnits,
				costValue,
				retailValue,
				lowStockItems.size(),
				pendingPOs,
				activeOrders.size(),
				totalRevenue,
				retailRevenue,
				wholesaleRevenue,
				unpaidReceivables,
				lowStockItems,
				recentOrders
		);
	}
}
