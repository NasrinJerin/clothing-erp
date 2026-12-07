package com.clothing.erp.config;

import com.clothing.erp.dto.ProcurementDtos.CreatePurchaseOrderRequest;
import com.clothing.erp.dto.ProcurementDtos.PurchaseOrderItemRequest;
import com.clothing.erp.dto.SalesDtos.CreateSalesOrderRequest;
import com.clothing.erp.dto.SalesDtos.SalesOrderItemRequest;
import com.clothing.erp.entity.AppUser;
import com.clothing.erp.entity.Category;
import com.clothing.erp.entity.Customer;
import com.clothing.erp.entity.CustomerType;
import com.clothing.erp.entity.PaymentAccount;
import com.clothing.erp.entity.PaymentAccountType;
import com.clothing.erp.entity.PaymentMethod;
import com.clothing.erp.entity.PaymentStatus;
import com.clothing.erp.entity.Product;
import com.clothing.erp.entity.ProductVariant;
import com.clothing.erp.entity.Role;
import com.clothing.erp.entity.SalesOrderStatus;
import com.clothing.erp.entity.StockMovement;
import com.clothing.erp.entity.StockMovementType;
import com.clothing.erp.entity.Supplier;
import com.clothing.erp.repository.AppUserRepository;
import com.clothing.erp.repository.CategoryRepository;
import com.clothing.erp.repository.CustomerRepository;
import com.clothing.erp.repository.PaymentAccountRepository;
import com.clothing.erp.repository.ProductRepository;
import com.clothing.erp.repository.ProductVariantRepository;
import com.clothing.erp.repository.SalesOrderRepository;
import com.clothing.erp.repository.StockMovementRepository;
import com.clothing.erp.repository.SupplierRepository;
import com.clothing.erp.service.ProcurementService;
import com.clothing.erp.service.SalesService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

@Component
public class DataSeeder implements CommandLineRunner {

	private final AppUserRepository userRepository;
	private final CategoryRepository categoryRepository;
	private final ProductRepository productRepository;
	private final ProductVariantRepository variantRepository;
	private final SupplierRepository supplierRepository;
	private final CustomerRepository customerRepository;
	private final StockMovementRepository stockMovementRepository;
	private final PaymentAccountRepository paymentAccountRepository;
	private final SalesOrderRepository salesOrderRepository;
	private final ProcurementService procurementService;
	private final SalesService salesService;
	private final PasswordEncoder passwordEncoder;
	private final JdbcTemplate jdbcTemplate;

	@Value("${erp.seed.enabled:true}")
	private boolean seedEnabled;

	public DataSeeder(AppUserRepository userRepository,
	                  CategoryRepository categoryRepository,
	                  ProductRepository productRepository,
	                  ProductVariantRepository variantRepository,
	                  SupplierRepository supplierRepository,
	                  CustomerRepository customerRepository,
	                  StockMovementRepository stockMovementRepository,
	                  PaymentAccountRepository paymentAccountRepository,
	                  SalesOrderRepository salesOrderRepository,
	                  ProcurementService procurementService,
	                  SalesService salesService,
	                  PasswordEncoder passwordEncoder,
	                  JdbcTemplate jdbcTemplate) {
		this.userRepository = userRepository;
		this.categoryRepository = categoryRepository;
		this.productRepository = productRepository;
		this.variantRepository = variantRepository;
		this.supplierRepository = supplierRepository;
		this.customerRepository = customerRepository;
		this.stockMovementRepository = stockMovementRepository;
		this.paymentAccountRepository = paymentAccountRepository;
		this.salesOrderRepository = salesOrderRepository;
		this.procurementService = procurementService;
		this.salesService = salesService;
		this.passwordEncoder = passwordEncoder;
		this.jdbcTemplate = jdbcTemplate;
	}

	@Override
	public void run(String... args) {
		migrateLegacySalesOrderColumns();

		if (!seedEnabled) {
			return;
		}
		seedUsers();
		seedPaymentAccounts();
		if (categoryRepository.count() == 0) {
			seedCatalogAndTransactions();
		}
		ensureValidCancelledOrderExample();
	}

	private void seedPaymentAccounts() {
		if (paymentAccountRepository.count() > 0) {
			return;
		}
		savePaymentAccount(PaymentAccountType.MFS, "bKash Merchant", "LoomTrack Studio", "01711-889900", "Merchant Pay", "Open bKash app -> Payment -> Enter Merchant No -> Paste TrxID below");
		savePaymentAccount(PaymentAccountType.MFS, "Nagad Merchant", "LoomTrack Studio", "01811-889900", "Merchant Pay", "Open Nagad app -> Merchant Pay -> Paste TrxID below");
		savePaymentAccount(PaymentAccountType.BANK, "City Bank PLC", "LoomTrack Apparel Ltd.", "1402987654001", "Gulshan Avenue Branch · Routing 225261729", "Transfer via BEFTN/NPSB and enter Bank Transfer Reference / TrxID");
	}

	private void savePaymentAccount(PaymentAccountType type, String provider, String holder, String number, String branch, String instructions) {
		PaymentAccount acc = new PaymentAccount();
		acc.setAccountType(type);
		acc.setProviderName(provider);
		acc.setAccountName(holder);
		acc.setAccountNumber(number);
		acc.setBranchOrRouting(branch);
		acc.setInstructions(instructions);
		acc.setActive(true);
		paymentAccountRepository.save(acc);
	}

	private void migrateLegacySalesOrderColumns() {
		try {
			// Ensure legacy H2 ENUM columns accept all current statuses & roles (e.g. PENDING, CLIENT)
			jdbcTemplate.execute("ALTER TABLE app_users ALTER COLUMN role VARCHAR(20) NOT NULL");
		} catch (Exception ignored) {
		}
		try {
			jdbcTemplate.execute("ALTER TABLE sales_orders ALTER COLUMN status VARCHAR(20) NOT NULL");
		} catch (Exception ignored) {
		}
		try {
			jdbcTemplate.execute("ALTER TABLE sales_orders ALTER COLUMN payment_status VARCHAR(20) NOT NULL");
		} catch (Exception ignored) {
		}
		try {
			List<Long> legacyIds = jdbcTemplate.query(
					"SELECT id, payment_status FROM sales_orders",
					(rs, rowNum) -> {
						String ps = rs.getString("payment_status");
						return (ps != null && !ps.equalsIgnoreCase("PAID") && !ps.equalsIgnoreCase("UNPAID"))
								? rs.getLong("id")
								: null;
					}
			).stream().filter(Objects::nonNull).toList();
			for (Long id : legacyIds) {
				jdbcTemplate.update("UPDATE sales_orders SET payment_status = 'UNPAID' WHERE id = ?", id);
			}
		} catch (Exception ignored) {
		}
		try {
			// Remove any invalid legacy orders that were both PAID and CANCELLED
			List<Long> invalidPaidCancelledIds = jdbcTemplate.query(
					"SELECT id, status, payment_status FROM sales_orders",
					(rs, rowNum) -> {
						String st = rs.getString("status");
						String ps = rs.getString("payment_status");
						return ("CANCELLED".equalsIgnoreCase(st) && "PAID".equalsIgnoreCase(ps))
								? rs.getLong("id")
								: null;
					}
			).stream().filter(Objects::nonNull).toList();
			for (Long id : invalidPaidCancelledIds) {
				jdbcTemplate.update("DELETE FROM sales_order_items WHERE sales_order_id = ?", id);
				jdbcTemplate.update("DELETE FROM sales_orders WHERE id = ?", id);
			}
		} catch (Exception ignored) {
		}
	}

	private void ensureValidCancelledOrderExample() {
		if (salesOrderRepository.existsByStatusAndPaymentStatus(SalesOrderStatus.CANCELLED, PaymentStatus.UNPAID)) {
			return;
		}
		Customer customer = customerRepository.findAllByOrderByNameAsc().stream()
				.filter(c -> "CUS-R01".equalsIgnoreCase(c.getCode()))
				.findFirst()
				.orElseGet(() -> customerRepository.findAllByOrderByNameAsc().stream().findFirst().orElse(null));
		ProductVariant variant = variantRepository.findBySkuIgnoreCase("PLO-105-OLV-XL")
				.filter(v -> v.getStockQuantity() >= 1)
				.orElseGet(() -> variantRepository.findAll().stream()
						.filter(v -> v.getStockQuantity() >= 1)
						.findFirst()
						.orElse(null));
		if (customer == null || variant == null) {
			return;
		}
		var cancelledExample = salesService.createSalesOrder(new CreateSalesOrderRequest(
				customer.getId(),
				CustomerType.RETAIL,
				PaymentStatus.UNPAID,
				PaymentMethod.CASH,
				BigDecimal.ZERO,
				new BigDecimal("5.0"),
				"Customer requested cancellation before dispatch (Unpaid COD)",
				List.of(new SalesOrderItemRequest(variant.getId(), 1, null))
		), "staff");
		salesService.cancelSalesOrder(cancelledExample.id(), "staff");
	}

	private void seedUsers() {
		if (userRepository.count() > 0) {
			return;
		}
		createUser("admin", "Tanvir Ahmed", "admin@clothingerp.local", "admin123", Role.ADMIN);
		createUser("manager", "Nusrat Jahan", "manager@clothingerp.local", "manager123", Role.MANAGER);
		createUser("staff", "Rafiqul Islam", "staff@clothingerp.local", "staff123", Role.STAFF);
	}

	private void createUser(String username, String fullName, String email, String rawPassword, Role role) {
		AppUser user = new AppUser();
		user.setUsername(username);
		user.setFullName(fullName);
		user.setEmail(email);
		user.setPasswordHash(passwordEncoder.encode(rawPassword));
		user.setRole(role);
		user.setActive(true);
		userRepository.save(user);
	}

	private void seedCatalogAndTransactions() {
		Category mens = saveCategory("MEN", "Men's Casual", "Shirts, polos, and everyday casual wear");
		Category womens = saveCategory("WMN", "Women's Collection", "Kurtis, tunics, and contemporary wear");
		Category denim = saveCategory("DNM", "Denim & Bottoms", "Selvedge jeans, chinos, and joggers");
		Category winter = saveCategory("WNT", "Winter Knitwear", "Hoodies, sweatshirts, and sweaters");

		Product oxfordShirt = saveProduct("STY-OXF-101", "Classic Oxford Cotton Shirt", "Urban Loom", mens, "All-Season", "100% Combed Cotton", "Tailored button-down collar Oxford shirt");
		ProductVariant vOxfM = saveVariant(oxfordShirt, "OXF-101-WHT-M", "M", "White", "890100101", "850", "1350", "1850", 42, 12);
		ProductVariant vOxfL = saveVariant(oxfordShirt, "OXF-101-WHT-L", "L", "White", "890100102", "850", "1350", "1850", 36, 12);
		ProductVariant vOxfNavL = saveVariant(oxfordShirt, "OXF-101-NVY-L", "L", "Navy Blue", "890100103", "850", "1350", "1850", 8, 12);

		Product poloTee = saveProduct("STY-PLO-105", "Pique Knit Polo T-Shirt", "Urban Loom", mens, "Spring/Summer", "220 GSM Cotton Pique", "Breathable signature knit polo");
		ProductVariant vPoloM = saveVariant(poloTee, "PLO-105-BLK-M", "M", "Charcoal Black", "890100201", "480", "780", "1150", 65, 15);
		ProductVariant vPoloXL = saveVariant(poloTee, "PLO-105-OLV-XL", "XL", "Olive Green", "890100202", "480", "780", "1150", 28, 15);

		Product linenKurti = saveProduct("STY-KRT-201", "Embroidered Linen Kurti", "Aarong Studio", womens, "Spring/Summer", "Pure Linen Blend", "Hand-stitched floral yoke detail");
		ProductVariant vKrtS = saveVariant(linenKurti, "KRT-201-MNT-S", "S", "Mint Green", "890100301", "920", "1480", "2150", 30, 10);
		ProductVariant vKrtM = saveVariant(linenKurti, "KRT-201-MRN-M", "M", "Maroon", "890100302", "920", "1480", "2150", 6, 10);

		Product slimDenim = saveProduct("STY-DNM-301", "Stretch Slim-Fit Denim Jeans", "Dhaka Denim Co.", denim, "All-Season", "12oz Stretch Indigo Denim", "5-pocket enzyme washed slim fit");
		ProductVariant vDnm32 = saveVariant(slimDenim, "DNM-301-IND-32", "32", "Dark Indigo", "890100401", "1050", "1650", "2450", 50, 15);
		ProductVariant vDnm34 = saveVariant(slimDenim, "DNM-301-IND-34", "34", "Dark Indigo", "890100402", "1050", "1650", "2450", 11, 15);

		Product fleeceHoodie = saveProduct("STY-HDY-401", "Heavyweight Fleece Hoodie", "Northwind", winter, "Autumn/Winter", "340 GSM Brushed Fleece", "Relaxed fit pullover hoodie with kangaroo pocket");
		ProductVariant vHdyL = saveVariant(fleeceHoodie, "HDY-401-GRY-L", "L", "Heather Grey", "890100501", "980", "1550", "2290", 38, 10);
		ProductVariant vHdyXL = saveVariant(fleeceHoodie, "HDY-401-BLK-XL", "XL", "Jet Black", "890100502", "980", "1550", "2290", 7, 10);

		Supplier dhakaMills = saveSupplier("SUP-001", "Dhaka Textile & Apparel Mills", "Mahmudul Hasan", "+880 1711-002211", "sales@dhakamills.com", "Tejgaon Industrial Area, Dhaka", "Net 30");
		Supplier narayanganjKnit = saveSupplier("SUP-002", "Narayanganj Knitwear Composite", "Farhana Akter", "+880 1819-445566", "orders@nknitwear.com", "Fatullah, Narayanganj", "Net 15");
		Supplier gazipurDenim = saveSupplier("SUP-003", "Gazipur Denim Works Ltd.", "Kamrul Islam", "+880 1911-778899", "export@gazipurdenim.com", "Konabari, Gazipur", "Net 30");

		Customer cWholesale1 = saveCustomer("CUS-W01", "Bashundhara Fashion House", CustomerType.WHOLESALE, "+880 1712-334455", "buying@bfashion.com", "Panthapath, Dhaka", "BIN-0049821");
		Customer cWholesale2 = saveCustomer("CUS-W02", "Chattogram Style Mart", CustomerType.WHOLESALE, "+880 1811-667788", "procurement@ctgstyle.com", "GEC Circle, Chattogram", "BIN-0091234");
		Customer cRetail1 = saveCustomer("CUS-R01", "Walk-in Retail Customer", CustomerType.RETAIL, "+880 1700-000000", "retail@clothingerp.local", "Dhanmondi Flagship Store", null);
		Customer cRetail2 = saveCustomer("CUS-R02", "Sadia Rahman", CustomerType.RETAIL, "+880 1611-223344", "sadia.r@example.com", "Uttara Sector 7, Dhaka", null);

		// Create & Receive one Purchase Order
		var po1 = procurementService.createPurchaseOrder(new CreatePurchaseOrderRequest(
				dhakaMills.getId(),
				LocalDate.now().plusDays(5),
				"Autumn restock batch for Oxford Shirts & Polo Tees",
				List.of(
						new PurchaseOrderItemRequest(vOxfM.getId(), 20, new BigDecimal("850.00")),
						new PurchaseOrderItemRequest(vPoloM.getId(), 25, new BigDecimal("480.00"))
				)
		), "manager");
		procurementService.receivePurchaseOrder(po1.id(), "manager");

		// Create one open Purchase Order for low-stock replenishment
		procurementService.createPurchaseOrder(new CreatePurchaseOrderRequest(
				gazipurDenim.getId(),
				LocalDate.now().plusDays(10),
				"Replenishment order for low-stock Denim 34 & Navy Oxford L",
				List.of(
						new PurchaseOrderItemRequest(vDnm34.getId(), 30, new BigDecimal("1050.00")),
						new PurchaseOrderItemRequest(vOxfNavL.getId(), 25, new BigDecimal("850.00")),
						new PurchaseOrderItemRequest(vHdyXL.getId(), 20, new BigDecimal("980.00"))
				)
		), "manager");

		// Seed sample Wholesale & Retail Sales Orders
		salesService.createSalesOrder(new CreateSalesOrderRequest(
				cWholesale1.getId(),
				CustomerType.WHOLESALE,
				PaymentStatus.PAID,
				PaymentMethod.BANK_TRANSFER,
				new BigDecimal("1500.00"),
				new BigDecimal("5.0"),
				"Monthly wholesale replenishment delivery",
				List.of(
						new SalesOrderItemRequest(vOxfM.getId(), 15, null),
						new SalesOrderItemRequest(vDnm32.getId(), 12, null),
						new SalesOrderItemRequest(vPoloM.getId(), 20, null)
				)
		), "manager");

		salesService.createSalesOrder(new CreateSalesOrderRequest(
				cWholesale2.getId(),
				CustomerType.WHOLESALE,
				PaymentStatus.UNPAID,
				PaymentMethod.BANK_TRANSFER,
				new BigDecimal("500.00"),
				new BigDecimal("5.0"),
				"Balance due on delivery",
				List.of(
						new SalesOrderItemRequest(vKrtS.getId(), 10, null),
						new SalesOrderItemRequest(vHdyL.getId(), 8, null)
				)
		), "staff");

		salesService.createSalesOrder(new CreateSalesOrderRequest(
				cRetail2.getId(),
				CustomerType.RETAIL,
				PaymentStatus.PAID,
				PaymentMethod.MOBILE_BANKING,
				BigDecimal.ZERO,
				new BigDecimal("7.5"),
				"Showroom counter purchase (bKash)",
				List.of(
						new SalesOrderItemRequest(vOxfL.getId(), 2, null),
						new SalesOrderItemRequest(vKrtM.getId(), 1, null),
						new SalesOrderItemRequest(vPoloXL.getId(), 2, null)
				)
		), "staff");

		// Keep narayanganjKnit & cRetail1 used without warnings
		if (narayanganjKnit.getId() == null || cRetail1.getId() == null) {
			throw new IllegalStateException("Seeded records missing IDs");
		}
	}

	private Category saveCategory(String code, String name, String desc) {
		Category c = new Category();
		c.setCode(code);
		c.setName(name);
		c.setDescription(desc);
		return categoryRepository.save(c);
	}

	private Product saveProduct(String styleCode, String name, String brand, Category category,
	                            String season, String fabric, String desc) {
		Product p = new Product();
		p.setStyleCode(styleCode);
		p.setName(name);
		p.setBrand(brand);
		p.setCategory(category);
		p.setSeason(season);
		p.setFabric(fabric);
		p.setDescription(desc);
		p.setActive(true);
		return productRepository.save(p);
	}

	private ProductVariant saveVariant(Product product, String sku, String size, String color, String barcode,
	                                   String cost, String wholesale, String retail, int stock, int reorder) {
		ProductVariant v = new ProductVariant();
		v.setProduct(product);
		v.setSku(sku);
		v.setSize(size);
		v.setColor(color);
		v.setBarcode(barcode);
		v.setCostPrice(new BigDecimal(cost));
		v.setWholesalePrice(new BigDecimal(wholesale));
		v.setRetailPrice(new BigDecimal(retail));
		v.setStockQuantity(stock);
		v.setReorderLevel(reorder);
		ProductVariant saved = variantRepository.save(v);

		StockMovement m = new StockMovement();
		m.setVariant(saved);
		m.setMovementType(StockMovementType.ADJUSTMENT);
		m.setQuantityChange(stock);
		m.setBalanceAfter(stock);
		m.setReferenceCode("OPENING-" + sku);
		m.setNote("Initial seeded inventory");
		m.setPerformedBy("system");
		stockMovementRepository.save(m);
		return saved;
	}

	private Supplier saveSupplier(String code, String name, String contact, String phone,
	                              String email, String address, String terms) {
		Supplier s = new Supplier();
		s.setCode(code);
		s.setName(name);
		s.setContactPerson(contact);
		s.setPhone(phone);
		s.setEmail(email);
		s.setAddress(address);
		s.setPaymentTerms(terms);
		s.setActive(true);
		return supplierRepository.save(s);
	}

	private Customer saveCustomer(String code, String name, CustomerType type, String phone,
	                              String email, String address, String taxId) {
		Customer c = new Customer();
		c.setCode(code);
		c.setName(name);
		c.setCustomerType(type);
		c.setPhone(phone);
		c.setEmail(email);
		c.setAddress(address);
		c.setTaxId(taxId);
		c.setActive(true);
		return customerRepository.save(c);
	}
}
