package com.clothing.erp;

import com.clothing.erp.entity.ProductVariant;
import com.clothing.erp.repository.CategoryRepository;
import com.clothing.erp.repository.CustomerRepository;
import com.clothing.erp.repository.ProductVariantRepository;
import com.clothing.erp.repository.SupplierRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClothingErpIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ProductVariantRepository variantRepository;

	@Autowired
	private SupplierRepository supplierRepository;

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private CategoryRepository categoryRepository;

	@Test
	void unauthenticatedApiAccessReturns401() throws Exception {
		mockMvc.perform(get("/api/dashboard/summary"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void roleBasedAccessControlIsEnforced() throws Exception {
		// Staff can view dashboard
		mockMvc.perform(get("/api/dashboard/summary")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalProducts").isNumber());

		// Staff cannot access admin user management
		mockMvc.perform(get("/api/users")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123")))
				.andExpect(status().isForbidden());

		// Staff cannot create categories
		mockMvc.perform(post("/api/categories")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"code\":\"TEST\",\"name\":\"Test Category\"}"))
				.andExpect(status().isForbidden());

		// Manager cannot access admin user management
		mockMvc.perform(get("/api/users")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("manager", "manager123")))
				.andExpect(status().isForbidden());

		// Admin can access user management
		mockMvc.perform(get("/api/users")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("admin", "admin123")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].username").value("admin"));
	}

	@Test
	void purchaseOrderReceiveIncrementsStockAndLogsMovement() throws Exception {
		ProductVariant variant = variantRepository.findBySkuIgnoreCase("OXF-101-NVY-L").orElseThrow();
		int initialStock = variant.getStockQuantity();
		Long supplierId = supplierRepository.findAllByOrderByNameAsc().getFirst().getId();

		String createPoJson = """
				{
				  "supplierId": %d,
				  "notes": "Integration test restock",
				  "items": [
				    { "variantId": %d, "quantity": 10, "unitCost": 840.00 }
				  ]
				}
				""".formatted(supplierId, variant.getId());

		String responseBody = mockMvc.perform(post("/api/purchase-orders")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("manager", "manager123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(createPoJson))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("ORDERED"))
				.andReturn()
				.getResponse()
				.getContentAsString();

		long poId = extractLongField(responseBody, "id");

		mockMvc.perform(patch("/api/purchase-orders/" + poId + "/receive")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("manager", "manager123")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("RECEIVED"));

		ProductVariant updated = variantRepository.findById(variant.getId()).orElseThrow();
		assertThat(updated.getStockQuantity()).isEqualTo(initialStock + 10);
	}

	@Test
	void salesOrderDeductsStockAndCancellationRestoresStock() throws Exception {
		ProductVariant variant = variantRepository.findBySkuIgnoreCase("DNM-301-IND-32").orElseThrow();
		int initialStock = variant.getStockQuantity();
		Long customerId = customerRepository.findAllByOrderByNameAsc().getFirst().getId();

		String createSaleJson = """
				{
				  "customerId": %d,
				  "channel": "WHOLESALE",
				  "paymentStatus": "UNPAID",
				  "paymentMethod": "BANK_TRANSFER",
				  "discountAmount": 0,
				  "taxRatePercent": 5,
				  "items": [
				    { "variantId": %d, "quantity": 3 }
				  ]
				}
				""".formatted(customerId, variant.getId());

		String saleBody = mockMvc.perform(post("/api/sales-orders")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(createSaleJson))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("CONFIRMED"))
				.andReturn()
				.getResponse()
				.getContentAsString();

		long orderId = extractLongField(saleBody, "id");

		ProductVariant afterSale = variantRepository.findById(variant.getId()).orElseThrow();
		assertThat(afterSale.getStockQuantity()).isEqualTo(initialStock - 3);

		mockMvc.perform(patch("/api/sales-orders/" + orderId + "/cancel")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));

		ProductVariant afterCancel = variantRepository.findById(variant.getId()).orElseThrow();
		assertThat(afterCancel.getStockQuantity()).isEqualTo(initialStock);
	}

	@Test
	void oversellingReturnsBadRequest() throws Exception {
		ProductVariant variant = variantRepository.findBySkuIgnoreCase("KRT-201-MRN-M").orElseThrow();
		Long customerId = customerRepository.findAllByOrderByNameAsc().getFirst().getId();

		String oversellJson = """
				{
				  "customerId": %d,
				  "channel": "RETAIL",
				  "items": [
				    { "variantId": %d, "quantity": 99999 }
				  ]
				}
				""".formatted(customerId, variant.getId());

		mockMvc.perform(post("/api/sales-orders")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(oversellJson))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").exists());
	}

	@Test
	void publicStorefrontCatalogCheckoutAndOrderTrackingWork() throws Exception {
		// 1. Public catalog works without authentication and hides costPrice
		String catalogJson = mockMvc.perform(get("/api/storefront/catalog"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.products").isArray())
				.andExpect(jsonPath("$.categories").isArray())
				.andReturn()
				.getResponse()
				.getContentAsString();
		assertThat(catalogJson).doesNotContain("costPrice");

		// 1b. Unauthenticated guest cannot place orders (must login as CLIENT)
		ProductVariant variant = variantRepository.findBySkuIgnoreCase("PLO-105-BLK-M").orElseThrow();
		int beforeStock = variant.getStockQuantity();
		String guestCheckout = """
				{
				  "customerName": "Guest Shopper",
				  "phone": "+880 1755-998877",
				  "address": "Mirpur 10, Dhaka",
				  "channel": "RETAIL",
				  "paymentMethod": "CASH",
				  "items": [ { "variantId": %d, "quantity": 1 } ]
				}
				""".formatted(variant.getId());
		mockMvc.perform(post("/api/storefront/orders")
						.contentType(MediaType.APPLICATION_JSON)
						.content(guestCheckout))
				.andExpect(status().isUnauthorized());

		// Register a CLIENT to perform checkout tests
		mockMvc.perform(post("/api/auth/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "fullName": "Mehedi Hasan",
								  "username": "mehedi_client",
								  "email": "mehedi.shop@example.com",
								  "phone": "+880 1755-998877",
								  "address": "Mirpur 10, Dhaka",
								  "password": "password123"
								}
								"""))
				.andExpect(status().isCreated());

		// 2. Wholesale minimum quantity rule enforced
		String tooSmallWholesale = """
				{
				  "customerName": "Small Buyer",
				  "phone": "+880 1755-111222",
				  "address": "Banani, Dhaka",
				  "channel": "WHOLESALE",
				  "paymentMethod": "BANK_TRANSFER",
				  "items": [ { "variantId": %d, "quantity": 2 } ]
				}
				""".formatted(variant.getId());
		mockMvc.perform(post("/api/storefront/orders")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("mehedi_client", "password123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(tooSmallWholesale))
				.andExpect(status().isBadRequest());

		// 3. Valid retail client checkout creates order and deducts inventory
		String retailCheckout = """
				{
				  "customerName": "Mehedi Hasan",
				  "phone": "+880 1755-998877",
				  "email": "mehedi.shop@example.com",
				  "address": "Mirpur 10, Dhaka",
				  "channel": "RETAIL",
				  "paymentMethod": "CASH",
				  "items": [ { "variantId": %d, "quantity": 2 } ]
				}
				""".formatted(variant.getId());
		String orderBody = mockMvc.perform(post("/api/storefront/orders")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("mehedi_client", "password123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(retailCheckout))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.channel").value("RETAIL"))
				.andExpect(jsonPath("$.paymentStatus").value("UNPAID"))
				.andReturn()
				.getResponse()
				.getContentAsString();

		String invoiceNumber = extractStringField(orderBody, "invoiceNumber");
		assertThat(variantRepository.findById(variant.getId()).orElseThrow().getStockQuantity())
				.isEqualTo(beforeStock - 2);

		// 4. Order tracking succeeds with matching phone, rejects wrong phone
		mockMvc.perform(get("/api/storefront/orders/track")
						.param("invoiceNumber", invoiceNumber)
						.param("phone", "8801755998877"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.invoiceNumber").value(invoiceNumber));

		mockMvc.perform(get("/api/storefront/orders/track")
						.param("invoiceNumber", invoiceNumber)
						.param("phone", "01900000000"))
				.andExpect(status().isNotFound());
	}

	@Test
	void autoStyleCodeAndDressImageUploadShowInClientStorefront() throws Exception {
		// 1. Check next auto-generated style code
		String nextCodeBody = mockMvc.perform(get("/api/products/next-style-code")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("admin", "admin123")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.styleCode").value("STY-0006"))
				.andReturn()
				.getResponse()
				.getContentAsString();
		assertThat(nextCodeBody).contains("STY-0006");

		// 2. Upload dress image
		MockMultipartFile mockImg = new MockMultipartFile(
				"file",
				"floral-dress.png",
				"image/png",
				new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}
		);
		String uploadBody = mockMvc.perform(multipart("/api/products/upload-image")
						.file(mockImg)
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("admin", "admin123")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.imageUrl").exists())
				.andReturn()
				.getResponse()
				.getContentAsString();
		String imageUrl = extractStringField(uploadBody, "imageUrl");
		assertThat(imageUrl).startsWith("/uploads/products/dress-").endsWith(".png");

		// 3. Create product without styleCode (must auto-generate STY-0006) + uploaded imageUrl
		Long categoryId = categoryRepository.findAll().getFirst().getId();
		String createProductJson = """
				{
				  "styleCode": "",
				  "name": "Floral Silk Midi Dress",
				  "brand": "LoomTrack Studio",
				  "categoryId": %d,
				  "season": "Spring/Summer",
				  "fabric": "Pure Silk",
				  "description": "Elegant floral dress",
				  "imageUrl": "%s",
				  "variants": [
				    {
				      "sku": "STY-0006-RED-M",
				      "size": "M",
				      "color": "Red",
				      "costPrice": 1200,
				      "wholesalePrice": 1800,
				      "retailPrice": 2500,
				      "stockQuantity": 15,
				      "reorderLevel": 5
				    }
				  ]
				}
				""".formatted(categoryId, imageUrl);

		mockMvc.perform(post("/api/products")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("admin", "admin123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(createProductJson))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.styleCode").value("STY-0006"))
				.andExpect(jsonPath("$.imageUrl").value(imageUrl));

		// 4. Verify next style code incremented to STY-0007
		mockMvc.perform(get("/api/products/next-style-code")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("admin", "admin123")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.styleCode").value("STY-0007"));

		// 5. Verify public storefront catalog includes the dress imageUrl and the image is publicly readable
		String catalogJson = mockMvc.perform(get("/api/storefront/catalog"))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		assertThat(catalogJson).contains(imageUrl);

		mockMvc.perform(get(imageUrl))
				.andExpect(status().isOk());
	}

	@Test
	void managerCanEditExistingProductAndVariantDetailsWhileStaffIsForbidden() throws Exception {
		ProductVariant variant = variantRepository.findBySkuIgnoreCase("OXF-101-WHT-M").orElseThrow();
		Long productId = variant.getProduct().getId();
		Long categoryId = categoryRepository.findAll().getFirst().getId();

		String updateProductJson = """
				{
				  "name": "Premium Oxford Cotton Shirt",
				  "brand": "Urban Loom Gold",
				  "categoryId": %d,
				  "season": "All-Season",
				  "fabric": "100%% Egyptian Cotton",
				  "description": "Updated tailored Oxford shirt",
				  "active": true
				}
				""".formatted(categoryId);

		// Staff cannot edit
		mockMvc.perform(put("/api/products/" + productId)
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(updateProductJson))
				.andExpect(status().isForbidden());

		// Manager can edit product
		mockMvc.perform(put("/api/products/" + productId)
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("manager", "manager123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(updateProductJson))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Premium Oxford Cotton Shirt"))
				.andExpect(jsonPath("$.brand").value("Urban Loom Gold"));

		// Manager can edit variant pricing & color
		String updateVariantJson = """
				{
				  "size": "M",
				  "color": "Pearl White",
				  "barcode": "890100101",
				  "costPrice": 880.00,
				  "wholesalePrice": 1400.00,
				  "retailPrice": 1950.00,
				  "reorderLevel": 15
				}
				""";
		mockMvc.perform(put("/api/products/variants/" + variant.getId())
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("manager", "manager123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(updateVariantJson))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.color").value("Pearl White"))
				.andExpect(jsonPath("$.retailPrice").value(1950.00));
	}

	@Test
	void wholesaleAndRetailPricesAutoCalculateFromCostAndCustomPricingRules() throws Exception {
		// 1. Default pricing rules: +50% wholesale, +100% retail
		mockMvc.perform(get("/api/pricing-rules")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("admin", "admin123")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.wholesaleMarkupPercent").value(50))
				.andExpect(jsonPath("$.retailMarkupPercent").value(100));

		Long categoryId = categoryRepository.findAll().getFirst().getId();
		String costOnlyProduct = """
				{
				  "name": "Auto Priced Summer Shirt",
				  "brand": "Urban Loom",
				  "categoryId": %d,
				  "variants": [
				    {
				      "sku": "AUTO-PRC-001",
				      "size": "L",
				      "color": "Sky Blue",
				      "costPrice": 1000,
				      "stockQuantity": 10,
				      "reorderLevel": 5
				    }
				  ]
				}
				""".formatted(categoryId);

		String createdBody = mockMvc.perform(post("/api/products")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("admin", "admin123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(costOnlyProduct))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.variants[0].costPrice").value(1000.00))
				.andExpect(jsonPath("$.variants[0].wholesalePrice").value(1500.00))
				.andExpect(jsonPath("$.variants[0].retailPrice").value(2000.00))
				.andReturn()
				.getResponse()
				.getContentAsString();
		long productId = extractLongField(createdBody, "id");

		// 2. Update pricing rules to +40% wholesale / +80% retail
		mockMvc.perform(put("/api/pricing-rules")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("manager", "manager123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"wholesaleMarkupPercent\":40,\"retailMarkupPercent\":80}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.wholesaleMarkupPercent").value(40.00))
				.andExpect(jsonPath("$.retailMarkupPercent").value(80.00));

		// 3. Adding a variant with costPrice only uses updated markup rules
		String costOnlyVariant = """
				{
				  "sku": "AUTO-PRC-002",
				  "size": "XL",
				  "color": "Beige",
				  "costPrice": 1000,
				  "stockQuantity": 12,
				  "reorderLevel": 4
				}
				""";
		mockMvc.perform(post("/api/products/" + productId + "/variants")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("manager", "manager123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(costOnlyVariant))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.wholesalePrice").value(1400.00))
				.andExpect(jsonPath("$.retailPrice").value(1800.00));
	}

	@Test
	void salesOrderStatusTransitionsManageInventoryAccurately() throws Exception {
		ProductVariant variant = variantRepository.findBySkuIgnoreCase("HDY-401-GRY-L").orElseThrow();
		int initialStock = variant.getStockQuantity();
		Long customerId = customerRepository.findAllByOrderByNameAsc().getFirst().getId();

		String createSaleJson = """
				{
				  "customerId": %d,
				  "channel": "RETAIL",
				  "paymentStatus": "UNPAID",
				  "paymentMethod": "CASH",
				  "items": [ { "variantId": %d, "quantity": 2 } ]
				}
				""".formatted(customerId, variant.getId());

		String saleBody = mockMvc.perform(post("/api/sales-orders")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(createSaleJson))
				.andExpect(status().isCreated())
				.andReturn()
				.getResponse()
				.getContentAsString();
		long orderId = extractLongField(saleBody, "id");
		assertThat(variantRepository.findById(variant.getId()).orElseThrow().getStockQuantity())
				.isEqualTo(initialStock - 2);

		// Transition PENDING -> SHIPPED -> DELIVERED (stock remains deducted once)
		for (String status : new String[]{"PENDING", "SHIPPED", "DELIVERED"}) {
			mockMvc.perform(patch("/api/sales-orders/" + orderId + "/status")
							.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123"))
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"status\":\"" + status + "\"}"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.status").value(status));
		}
		assertThat(variantRepository.findById(variant.getId()).orElseThrow().getStockQuantity())
				.isEqualTo(initialStock - 2);

		// Transition UNPAID order to CANCELLED restores stock
		mockMvc.perform(patch("/api/sales-orders/" + orderId + "/status")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"CANCELLED\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));
		assertThat(variantRepository.findById(variant.getId()).orElseThrow().getStockQuantity())
				.isEqualTo(initialStock);

		// Reactivating to CONFIRMED re-deducts stock cleanly
		mockMvc.perform(patch("/api/sales-orders/" + orderId + "/status")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"CONFIRMED\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CONFIRMED"));
		assertThat(variantRepository.findById(variant.getId()).orElseThrow().getStockQuantity())
				.isEqualTo(initialStock - 2);

		// Mark as PAID — once PAID, cancellation MUST be blocked!
		mockMvc.perform(patch("/api/sales-orders/" + orderId + "/payment")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"paymentStatus\":\"PAID\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paymentStatus").value("PAID"));

		mockMvc.perform(patch("/api/sales-orders/" + orderId + "/status")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"CANCELLED\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Paid orders cannot be cancelled."));
	}

	@Test
	void adminPaymentGatewaysShowInCheckoutAndOnlineMfsAndCardPaymentsWork() throws Exception {
		// 1. Admin creates a new MFS merchant account
		String createAccJson = """
				{
				  "accountType": "MFS",
				  "providerName": "Rocket Merchant",
				  "accountName": "LoomTrack Official",
				  "accountNumber": "01911-556677-8",
				  "branchOrRouting": "Merchant Pay",
				  "instructions": "Pay via Rocket and paste TrxID"
				}
				""";
		String accBody = mockMvc.perform(post("/api/payment-accounts")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("admin", "admin123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(createAccJson))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.providerName").value("Rocket Merchant"))
				.andReturn()
				.getResponse()
				.getContentAsString();
		long rocketId = extractLongField(accBody, "id");

		// 2. Public storefront payment-accounts lists the newly added account
		String pubAccounts = mockMvc.perform(get("/api/storefront/payment-accounts"))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		assertThat(pubAccounts).contains("Rocket Merchant").contains("01911-556677-8");

		// Register a CLIENT for online MFS & Card payment checks
		mockMvc.perform(post("/api/auth/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "fullName": "Tariqul Islam",
								  "username": "tariqul_pay",
								  "email": "tariqul.pay@example.com",
								  "phone": "+880 1711-223399",
								  "address": "Uttara, Dhaka",
								  "password": "password123"
								}
								"""))
				.andExpect(status().isCreated());

		// 3. MFS checkout without TrxID fails with 400
		ProductVariant variant = variantRepository.findBySkuIgnoreCase("PLO-105-OLV-XL").orElseThrow();
		String missingTrxJson = """
				{
				  "customerName": "Tariqul Islam",
				  "phone": "+880 1711-223399",
				  "address": "Uttara, Dhaka",
				  "channel": "RETAIL",
				  "paymentMethod": "MOBILE_BANKING",
				  "paymentAccountId": %d,
				  "transactionId": "",
				  "items": [ { "variantId": %d, "quantity": 1 } ]
				}
				""".formatted(rocketId, variant.getId());
		mockMvc.perform(post("/api/storefront/orders")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("tariqul_pay", "password123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(missingTrxJson))
				.andExpect(status().isBadRequest());

		// 4. MFS checkout with valid merchant account + TrxID succeeds as PAID
		String validMfsJson = """
				{
				  "customerName": "Tariqul Islam",
				  "phone": "+880 1711-223399",
				  "address": "Uttara, Dhaka",
				  "channel": "RETAIL",
				  "paymentMethod": "MOBILE_BANKING",
				  "paymentAccountId": %d,
				  "transactionId": "RKT987654",
				  "items": [ { "variantId": %d, "quantity": 1 } ]
				}
				""".formatted(rocketId, variant.getId());
		mockMvc.perform(post("/api/storefront/orders")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("tariqul_pay", "password123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(validMfsJson))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.paymentStatus").value("PAID"))
				.andExpect(jsonPath("$.paymentProvider").value("Rocket Merchant"))
				.andExpect(jsonPath("$.merchantAccountNumber").value("01911-556677-8"))
				.andExpect(jsonPath("$.transactionId").value("RKT987654"));

		// 5. Card checkout validates card, masks to last 4 digits, and never returns raw card or CVC
		String validCardJson = """
				{
				  "customerName": "Farzana Kabir",
				  "phone": "+880 1812-334499",
				  "address": "Gulshan 2, Dhaka",
				  "channel": "RETAIL",
				  "paymentMethod": "CARD",
				  "cardHolderName": "Farzana Kabir",
				  "cardNumber": "4242 4242 4242 4242",
				  "cardExpiry": "12/29",
				  "cardCvc": "789",
				  "items": [ { "variantId": %d, "quantity": 1 } ]
				}
				""".formatted(variant.getId());
		String cardOrderBody = mockMvc.perform(post("/api/storefront/orders")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("tariqul_pay", "password123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(validCardJson))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.paymentStatus").value("PAID"))
				.andExpect(jsonPath("$.paymentProvider").value("Visa •••• 4242"))
				.andReturn()
				.getResponse()
				.getContentAsString();
		assertThat(cardOrderBody).doesNotContain("4242 4242 4242 4242").doesNotContain("789");
	}

	@Test
	void clientRegistrationForgotResetPasswordAndLandingRoutesWork() throws Exception {
		// 1. Register a new CLIENT account
		String registerJson = """
				{
				  "fullName": "Nadia Rahman",
				  "username": "nadia_client",
				  "email": "nadia.client@example.com",
				  "phone": "+880 1799-112233",
				  "address": "Banani Road 11, Dhaka",
				  "customerType": "RETAIL",
				  "password": "oldpassword123"
				}
				""";
		mockMvc.perform(post("/api/auth/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(registerJson))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.username").value("nadia_client"))
				.andExpect(jsonPath("$.role").value("CLIENT"));

		// 2. CLIENT can view their own storefront orders, but CANNOT access internal ERP dashboard
		mockMvc.perform(get("/api/storefront/my-orders")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("nadia_client", "oldpassword123")))
				.andExpect(status().isOk());

		mockMvc.perform(get("/api/dashboard/summary")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("nadia_client", "oldpassword123")))
				.andExpect(status().isForbidden());

		// 3. Forgot password generates 6-digit reset code
		String fpBody = mockMvc.perform(post("/api/auth/forgot-password")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"identifier\":\"nadia.client@example.com\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.resetCode").isNotEmpty())
				.andReturn()
				.getResponse()
				.getContentAsString();
		String resetCode = extractStringField(fpBody, "resetCode");

		// 4. Reset password with valid code
		String resetJson = """
				{
				  "identifier": "nadia.client@example.com",
				  "resetCode": "%s",
				  "newPassword": "newpassword456"
				}
				""".formatted(resetCode);
		mockMvc.perform(post("/api/auth/reset-password")
						.contentType(MediaType.APPLICATION_JSON)
						.content(resetJson))
				.andExpect(status().isOk());

		// 5. Old password rejected, new password works!
		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"nadia_client\",\"password\":\"oldpassword123\"}"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"nadia.client@example.com\",\"password\":\"newpassword456\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("nadia_client"))
				.andExpect(jsonPath("$.role").value("CLIENT"));

		// 6. Admin, Manager, and Staff are blocked from placing storefront orders (preview-only)
		ProductVariant variant = variantRepository.findBySkuIgnoreCase("PLO-105-BLK-M").orElseThrow();
		String staffOrderJson = """
				{
				  "customerName": "Internal Admin",
				  "phone": "+880 1700-112233",
				  "address": "Dhaka",
				  "channel": "RETAIL",
				  "paymentMethod": "CASH",
				  "items": [ { "variantId": %d, "quantity": 1 } ]
				}
				""".formatted(variant.getId());
		mockMvc.perform(post("/api/storefront/orders")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("admin", "admin123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(staffOrderJson))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/storefront/orders")
						.with(SecurityMockMvcRequestPostProcessors.httpBasic("staff", "staff123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(staffOrderJson))
				.andExpect(status().isForbidden());
	}

	private long extractLongField(String json, String field) {
		String key = "\"" + field + "\":";
		int start = json.indexOf(key) + key.length();
		int end = start;
		while (end < json.length() && Character.isDigit(json.charAt(end))) {
			end++;
		}
		return Long.parseLong(json.substring(start, end));
	}

	private String extractStringField(String json, String field) {
		String key = "\"" + field + "\":\"";
		int start = json.indexOf(key) + key.length();
		int end = json.indexOf('"', start);
		return json.substring(start, end);
	}
}
