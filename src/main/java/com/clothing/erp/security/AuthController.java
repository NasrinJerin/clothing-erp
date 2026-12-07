package com.clothing.erp.security;

import com.clothing.erp.entity.AppUser;
import com.clothing.erp.entity.Customer;
import com.clothing.erp.entity.CustomerType;
import com.clothing.erp.entity.PasswordResetToken;
import com.clothing.erp.entity.Role;
import com.clothing.erp.exception.BadRequestException;
import com.clothing.erp.exception.ResourceNotFoundException;
import com.clothing.erp.repository.AppUserRepository;
import com.clothing.erp.repository.CustomerRepository;
import com.clothing.erp.repository.PasswordResetTokenRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private static final SecureRandom RANDOM = new SecureRandom();

	private final AuthenticationManager authenticationManager;
	private final SecurityContextRepository securityContextRepository;
	private final AppUserRepository userRepository;
	private final CustomerRepository customerRepository;
	private final PasswordResetTokenRepository resetTokenRepository;
	private final PasswordEncoder passwordEncoder;

	public AuthController(AuthenticationManager authenticationManager,
	                      SecurityContextRepository securityContextRepository,
	                      AppUserRepository userRepository,
	                      CustomerRepository customerRepository,
	                      PasswordResetTokenRepository resetTokenRepository,
	                      PasswordEncoder passwordEncoder) {
		this.authenticationManager = authenticationManager;
		this.securityContextRepository = securityContextRepository;
		this.userRepository = userRepository;
		this.customerRepository = customerRepository;
		this.resetTokenRepository = resetTokenRepository;
		this.passwordEncoder = passwordEncoder;
	}

	@PostMapping("/login")
	public AuthUserResponse login(@Valid @RequestBody LoginRequest request,
	                              HttpServletRequest httpRequest,
	                              HttpServletResponse httpResponse) {
		Authentication authentication = authenticationManager.authenticate(
				UsernamePasswordAuthenticationToken.unauthenticated(request.username().trim(), request.password())
		);
		persistAuthentication(authentication, httpRequest, httpResponse);
		return toResponse(authentication.getName());
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	@Transactional
	public AuthUserResponse register(@Valid @RequestBody RegisterRequest request,
	                                 HttpServletRequest httpRequest,
	                                 HttpServletResponse httpResponse) {
		String username = request.username().trim().toLowerCase();
		String email = request.email().trim().toLowerCase();
		if (userRepository.existsByUsernameIgnoreCase(username)) {
			throw new BadRequestException("This username is already taken. Please choose another.");
		}
		if (userRepository.existsByEmailIgnoreCase(email)) {
			throw new BadRequestException("An account with this email already exists. Please sign in.");
		}

		AppUser user = new AppUser();
		user.setUsername(username);
		user.setFullName(request.fullName().trim());
		user.setEmail(email);
		user.setPhone(request.phone() != null ? request.phone().trim() : null);
		user.setAddress(request.address() != null ? request.address().trim() : null);
		user.setPasswordHash(passwordEncoder.encode(request.password()));
		user.setRole(Role.CLIENT);
		user.setActive(true);
		userRepository.save(user);

		// Link or create a Customer profile for the registered client
		if (user.getPhone() != null && !user.getPhone().isBlank()) {
			customerRepository.findFirstByPhone(user.getPhone()).orElseGet(() -> {
				Customer c = new Customer();
				long seq = customerRepository.count() + 1;
				String code = "CUS-REG-%04d".formatted(seq);
				while (customerRepository.existsByCodeIgnoreCase(code)) {
					seq++;
					code = "CUS-REG-%04d".formatted(seq);
				}
				c.setCode(code);
				c.setName(user.getFullName());
				c.setCustomerType(request.customerType() != null ? request.customerType() : CustomerType.RETAIL);
				c.setPhone(user.getPhone());
				c.setEmail(user.getEmail());
				c.setAddress(user.getAddress());
				c.setActive(true);
				return customerRepository.save(c);
			});
		}

		Authentication authentication = authenticationManager.authenticate(
				UsernamePasswordAuthenticationToken.unauthenticated(username, request.password())
		);
		persistAuthentication(authentication, httpRequest, httpResponse);
		return toResponse(username);
	}

	@PostMapping("/forgot-password")
	@Transactional
	public ForgotPasswordResponse forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
		String key = request.identifier().trim();
		AppUser user = userRepository.findByUsernameIgnoreCase(key)
				.or(() -> userRepository.findByEmailIgnoreCase(key))
				.orElseThrow(() -> new ResourceNotFoundException("No account found with that username or email."));
		if (!user.isActive()) {
			throw new BadRequestException("This account is deactivated. Contact an administrator.");
		}

		String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
		PasswordResetToken token = new PasswordResetToken();
		token.setUser(user);
		token.setResetCode(code);
		token.setExpiresAt(LocalDateTime.now().plusMinutes(15));
		token.setUsed(false);
		resetTokenRepository.save(token);

		return new ForgotPasswordResponse(
				"Password reset code generated (valid for 15 minutes). Use the code below to set a new password.",
				user.getUsername(),
				code
		);
	}

	@PostMapping("/reset-password")
	@Transactional
	public Map<String, String> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
		String key = request.identifier().trim();
		AppUser user = userRepository.findByUsernameIgnoreCase(key)
				.or(() -> userRepository.findByEmailIgnoreCase(key))
				.orElseThrow(() -> new ResourceNotFoundException("No account found with that username or email."));

		PasswordResetToken token = resetTokenRepository
				.findTopByUser_IdAndResetCodeAndUsedFalseOrderByIdDesc(user.getId(), request.resetCode().trim())
				.orElseThrow(() -> new BadRequestException("Invalid or already used reset code."));

		if (token.getExpiresAt().isBefore(LocalDateTime.now())) {
			throw new BadRequestException("This reset code has expired. Please request a new one.");
		}

		user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
		userRepository.save(user);

		token.setUsed(true);
		resetTokenRepository.save(token);

		return Map.of("message", "Password has been reset successfully. You can now sign in with your new password.");
	}

	@PostMapping("/logout")
	public ResponseEntity<Map<String, String>> logout(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.invalidate();
		}
		SecurityContextHolder.clearContext();
		return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
	}

	@GetMapping("/me")
	public AuthUserResponse me(Authentication authentication) {
		return toResponse(authentication.getName());
	}

	private void persistAuthentication(Authentication authentication,
	                                   HttpServletRequest httpRequest,
	                                   HttpServletResponse httpResponse) {
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(authentication);
		SecurityContextHolder.setContext(context);
		securityContextRepository.saveContext(context, httpRequest, httpResponse);
	}

	private AuthUserResponse toResponse(String username) {
		AppUser user = userRepository.findByUsernameIgnoreCase(username)
				.orElseThrow(() -> new IllegalStateException("Authenticated user not found"));
		return new AuthUserResponse(
				user.getId(),
				user.getUsername(),
				user.getFullName(),
				user.getEmail(),
				user.getPhone(),
				user.getAddress(),
				user.getRole().name()
		);
	}

	public record LoginRequest(
			@NotBlank(message = "Username or email is required") String username,
			@NotBlank(message = "Password is required") String password
	) {
	}

	public record RegisterRequest(
			@NotBlank(message = "Full name is required") String fullName,
			@NotBlank(message = "Username is required") @Size(min = 3, max = 50, message = "Username must be 3 to 50 characters") String username,
			@NotBlank(message = "Email is required") @Email(message = "Valid email is required") String email,
			@NotBlank(message = "Phone number is required") String phone,
			@NotBlank(message = "Delivery address is required") String address,
			CustomerType customerType,
			@NotBlank(message = "Password is required") @Size(min = 6, message = "Password must be at least 6 characters") String password
	) {
	}

	public record ForgotPasswordRequest(
			@NotBlank(message = "Username or email is required") String identifier
	) {
	}

	public record ForgotPasswordResponse(
			String message,
			String username,
			String resetCode
	) {
	}

	public record ResetPasswordRequest(
			@NotBlank(message = "Username or email is required") String identifier,
			@NotBlank(message = "Reset code is required") String resetCode,
			@NotBlank(message = "New password is required") @Size(min = 6, message = "Password must be at least 6 characters") String newPassword
	) {
	}

	public record AuthUserResponse(
			Long id,
			String username,
			String fullName,
			String email,
			String phone,
			String address,
			String role
	) {
	}
}
