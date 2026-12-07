package com.clothing.erp.service;

import com.clothing.erp.dto.PaymentAccountDtos.PaymentAccountDto;
import com.clothing.erp.dto.SalesDtos.CreateSalesOrderRequest;
import com.clothing.erp.dto.SalesDtos.SalesOrderDto;
import com.clothing.erp.dto.SalesDtos.SalesOrderItemRequest;
import com.clothing.erp.dto.StorefrontDtos.StorefrontCatalogResponse;
import com.clothing.erp.dto.StorefrontDtos.StorefrontOrderRequest;
import com.clothing.erp.dto.StorefrontDtos.StorefrontProductDto;
import com.clothing.erp.dto.StorefrontDtos.StorefrontVariantDto;
import com.clothing.erp.entity.AppUser;
import com.clothing.erp.entity.Customer;
import com.clothing.erp.entity.CustomerType;
import com.clothing.erp.entity.PaymentAccount;
import com.clothing.erp.entity.PaymentMethod;
import com.clothing.erp.entity.PaymentStatus;
import com.clothing.erp.entity.Product;
import com.clothing.erp.entity.SalesOrder;
import com.clothing.erp.exception.BadRequestException;
import com.clothing.erp.exception.ResourceNotFoundException;
import com.clothing.erp.repository.AppUserRepository;
import com.clothing.erp.repository.CustomerRepository;
import com.clothing.erp.repository.PaymentAccountRepository;
import com.clothing.erp.repository.ProductRepository;
import com.clothing.erp.repository.SalesOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

@Service
public class StorefrontService {

	private static final BigDecimal DEFAULT_VAT_PERCENT = new BigDecimal("5.0");

	private final CatalogService catalogService;
	private final SalesService salesService;
	private final PaymentAccountService paymentAccountService;
	private final ProductRepository productRepository;
	private final CustomerRepository customerRepository;
	private final SalesOrderRepository salesOrderRepository;
	private final PaymentAccountRepository paymentAccountRepository;
	private final AppUserRepository appUserRepository;

	public StorefrontService(CatalogService catalogService,
	                         SalesService salesService,
	                         PaymentAccountService paymentAccountService,
	                         ProductRepository productRepository,
	                         CustomerRepository customerRepository,
	                         SalesOrderRepository salesOrderRepository,
	                         PaymentAccountRepository paymentAccountRepository,
	                         AppUserRepository appUserRepository) {
		this.catalogService = catalogService;
		this.salesService = salesService;
		this.paymentAccountService = paymentAccountService;
		this.productRepository = productRepository;
		this.customerRepository = customerRepository;
		this.salesOrderRepository = salesOrderRepository;
		this.paymentAccountRepository = paymentAccountRepository;
		this.appUserRepository = appUserRepository;
	}

	@Transactional(readOnly = true)
	public StorefrontCatalogResponse getCatalog() {
		var categories = catalogService.listCategories();
		var products = productRepository.findAllWithDetails().stream()
				.filter(Product::isActive)
				.map(this::toStorefrontProduct)
				.toList();
		return new StorefrontCatalogResponse(categories, products);
	}

	@Transactional(readOnly = true)
	public List<PaymentAccountDto> getActivePaymentAccounts() {
		return paymentAccountService.listActive();
	}

	@Transactional
	public SalesOrderDto placeClientOrder(StorefrontOrderRequest request) {
		CustomerType channel = request.channel() != null ? request.channel() : CustomerType.RETAIL;
		if (channel == CustomerType.WHOLESALE) {
			int totalQty = request.items().stream().mapToInt(i -> i.quantity()).sum();
			if (totalQty < 5) {
				throw new BadRequestException("Wholesale orders require a minimum total quantity of 5 pieces.");
			}
		}

		PaymentMethod method = request.paymentMethod() != null ? request.paymentMethod() : PaymentMethod.CASH;
		PaymentStatus initialPayment;
		String paymentProvider = null;
		String merchantAccountNumber = null;
		String transactionId = null;

		if (method == PaymentMethod.CASH) {
			initialPayment = PaymentStatus.UNPAID;
			paymentProvider = "Cash on Delivery";
		} else if (method == PaymentMethod.CARD) {
			String maskedCard = validateAndMaskCard(request.cardNumber(), request.cardExpiry(), request.cardCvc());
			initialPayment = PaymentStatus.PAID;
			paymentProvider = maskedCard;
			transactionId = "CARD-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
		} else {
			// MOBILE_BANKING or BANK_TRANSFER (MFS / Bank / Merchant account + TrxID)
			if (request.paymentAccountId() == null) {
				throw new BadRequestException("Please select a merchant / bank account to pay into.");
			}
			if (request.transactionId() == null || request.transactionId().trim().length() < 4) {
				throw new BadRequestException("Please enter a valid Transaction ID (TrxID, at least 4 characters).");
			}
			PaymentAccount account = paymentAccountRepository.findById(request.paymentAccountId())
					.filter(PaymentAccount::isActive)
					.orElseThrow(() -> new BadRequestException("Selected merchant payment account is not available."));
			initialPayment = PaymentStatus.PAID;
			paymentProvider = account.getProviderName();
			merchantAccountNumber = account.getAccountNumber();
			transactionId = request.transactionId().trim().toUpperCase();
		}

		String normalizedPhone = request.phone().trim();
		Customer customer = customerRepository.findFirstByPhone(normalizedPhone)
				.orElseGet(() -> createWebCustomer(request, channel, normalizedPhone));

		if (request.address() != null && !request.address().isBlank()) {
			customer.setAddress(request.address().trim());
		}
		if (request.email() != null && !request.email().isBlank()) {
			customer.setEmail(request.email().trim());
		}
		customerRepository.save(customer);

		List<SalesOrderItemRequest> items = request.items().stream()
				.map(i -> new SalesOrderItemRequest(i.variantId(), i.quantity(), null))
				.toList();

		String notePrefix = "[Client Storefront]";
		String note = (request.notes() != null && !request.notes().isBlank())
				? notePrefix + " " + request.notes().trim()
				: notePrefix + " Online " + channel.name().toLowerCase() + " order";

		return salesService.createSalesOrder(new CreateSalesOrderRequest(
				customer.getId(),
				channel,
				initialPayment,
				method,
				BigDecimal.ZERO,
				DEFAULT_VAT_PERCENT,
				note,
				items
		), "client-portal", paymentProvider, merchantAccountNumber, transactionId);
	}

	private String validateAndMaskCard(String cardNumber, String cardExpiry, String cardCvc) {
		String digits = digitsOnly(cardNumber);
		if (digits.length() < 13 || digits.length() > 19) {
			throw new BadRequestException("Please enter a valid card number (13 to 19 digits).");
		}
		if (cardExpiry == null || !cardExpiry.trim().matches("^(0[1-9]|1[0-2])\\s*/\\s*(\\d{2}|\\d{4})$")) {
			throw new BadRequestException("Please enter card expiry date in MM/YY format.");
		}
		String[] parts = cardExpiry.trim().split("/");
		int month = Integer.parseInt(parts[0].trim());
		String yearStr = parts[1].trim();
		int year = yearStr.length() == 2 ? 2000 + Integer.parseInt(yearStr) : Integer.parseInt(yearStr);
		if (YearMonth.of(year, month).isBefore(YearMonth.now())) {
			throw new BadRequestException("This card has expired. Please use a valid card.");
		}
		String cvcDigits = digitsOnly(cardCvc);
		if (cvcDigits.length() < 3 || cvcDigits.length() > 4) {
			throw new BadRequestException("Please enter a valid 3 or 4 digit CVC code.");
		}
		String brand = digits.startsWith("4") ? "Visa"
				: (digits.startsWith("5") || digits.startsWith("2")) ? "Mastercard"
				: digits.startsWith("3") ? "Amex" : "Card";
		String last4 = digits.substring(digits.length() - 4);
		return brand + " •••• " + last4;
	}

	@Transactional(readOnly = true)
	public List<SalesOrderDto> getMyOrders(String username) {
		AppUser user = appUserRepository.findByUsernameIgnoreCase(username)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
		String userPhoneDigits = digitsOnly(user.getPhone());
		String userEmail = user.getEmail() != null ? user.getEmail().trim().toLowerCase() : "";

		return salesOrderRepository.findAllWithDetails().stream()
				.filter(o -> {
					boolean phoneMatch = !userPhoneDigits.isEmpty()
							&& userPhoneDigits.equals(digitsOnly(o.getCustomer().getPhone()));
					boolean emailMatch = !userEmail.isEmpty()
							&& o.getCustomer().getEmail() != null
							&& userEmail.equalsIgnoreCase(o.getCustomer().getEmail().trim());
					return phoneMatch || emailMatch;
				})
				.map(salesService::toSalesOrderDto)
				.toList();
	}

	@Transactional(readOnly = true)
	public SalesOrderDto trackOrder(String invoiceNumber, String phone) {
		if (invoiceNumber == null || invoiceNumber.isBlank() || phone == null || phone.isBlank()) {
			throw new BadRequestException("Both invoice number and phone number are required to track an order.");
		}
		SalesOrder order = salesOrderRepository.findByInvoiceNumberWithDetails(invoiceNumber.trim())
				.orElseThrow(() -> new ResourceNotFoundException("No order found with invoice: " + invoiceNumber.trim()));

		String storedDigits = digitsOnly(order.getCustomer().getPhone());
		String queryDigits = digitsOnly(phone);
		if (storedDigits.isEmpty() || !storedDigits.equals(queryDigits)) {
			throw new ResourceNotFoundException("No matching order found for the provided invoice and phone number.");
		}

		return salesService.toSalesOrderDto(order);
	}

	private Customer createWebCustomer(StorefrontOrderRequest request, CustomerType channel, String phone) {
		Customer c = new Customer();
		long seq = customerRepository.count() + 1;
		String code = "CUS-WEB-%04d".formatted(seq);
		while (customerRepository.existsByCodeIgnoreCase(code)) {
			seq++;
			code = "CUS-WEB-%04d".formatted(seq);
		}
		c.setCode(code);
		c.setName(request.customerName().trim());
		c.setCustomerType(channel);
		c.setPhone(phone);
		c.setEmail(request.email() != null ? request.email().trim() : null);
		c.setAddress(request.address().trim());
		c.setActive(true);
		return customerRepository.save(c);
	}

	private StorefrontProductDto toStorefrontProduct(Product p) {
		List<StorefrontVariantDto> variants = p.getVariants().stream()
				.map(v -> new StorefrontVariantDto(
						v.getId(),
						v.getSku(),
						v.getSize(),
						v.getColor(),
						v.getRetailPrice(),
						v.getWholesalePrice(),
						v.getStockQuantity()
				))
				.toList();
		int totalAvailable = variants.stream().mapToInt(StorefrontVariantDto::availableStock).sum();
		return new StorefrontProductDto(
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
				totalAvailable,
				variants
		);
	}

	private String digitsOnly(String input) {
		if (input == null) {
			return "";
		}
		return input.replaceAll("\\D+", "");
	}
}
