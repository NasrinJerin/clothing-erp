package com.clothing.erp.dto;

import java.math.BigDecimal;
import java.util.List;

public final class DashboardDtos {

	private DashboardDtos() {
	}

	public record DashboardSummaryDto(
			long totalProducts,
			long totalVariants,
			long totalUnitsInStock,
			BigDecimal inventoryCostValue,
			BigDecimal inventoryRetailValue,
			long lowStockCount,
			long pendingPurchaseOrders,
			long totalSalesOrders,
			BigDecimal totalRevenue,
			BigDecimal retailRevenue,
			BigDecimal wholesaleRevenue,
			BigDecimal unpaidReceivables,
			List<CatalogDtos.VariantDto> lowStockItems,
			List<SalesDtos.SalesOrderDto> recentOrders
	) {
	}
}
