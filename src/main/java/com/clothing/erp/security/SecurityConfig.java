package com.clothing.erp.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http
				.csrf(AbstractHttpConfigurer::disable)
				.headers(headers -> headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers("/", "/index.html", "/shop", "/shop.html", "/client", "/erp", "/erp.html", "/admin", "/css/**", "/js/**", "/uploads/**", "/favicon.ico", "/error").permitAll()
						.requestMatchers("/h2-console/**").permitAll()
						.requestMatchers("/api/auth/login", "/api/auth/logout", "/api/auth/register", "/api/auth/forgot-password", "/api/auth/reset-password").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/storefront/catalog", "/api/storefront/payment-accounts", "/api/storefront/orders/track").permitAll()
						.requestMatchers(HttpMethod.POST, "/api/storefront/orders").hasRole("CLIENT")
						.requestMatchers("/api/auth/me", "/api/storefront/my-orders").authenticated()
						.requestMatchers("/api/users/**").hasRole("ADMIN")
						.requestMatchers(HttpMethod.POST, "/api/categories/**", "/api/products/**", "/api/inventory/adjust", "/api/payment-accounts/**").hasAnyRole("ADMIN", "MANAGER")
						.requestMatchers(HttpMethod.PUT, "/api/products/**", "/api/pricing-rules", "/api/payment-accounts/**").hasAnyRole("ADMIN", "MANAGER")
						.requestMatchers(HttpMethod.PATCH, "/api/payment-accounts/**").hasAnyRole("ADMIN", "MANAGER")
						.requestMatchers(HttpMethod.DELETE, "/api/**").hasRole("ADMIN")
						.requestMatchers(HttpMethod.POST, "/api/suppliers/**", "/api/purchase-orders/**").hasAnyRole("ADMIN", "MANAGER")
						.requestMatchers(HttpMethod.PATCH, "/api/purchase-orders/**").hasAnyRole("ADMIN", "MANAGER")
						.requestMatchers("/api/**").hasAnyRole("ADMIN", "MANAGER", "STAFF")
						.anyRequest().permitAll()
				)
				.httpBasic(Customizer.withDefaults())
				.exceptionHandling(ex -> ex
						.authenticationEntryPoint((request, response, authException) -> {
							response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
							response.setContentType(MediaType.APPLICATION_JSON_VALUE);
							response.getWriter().write("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Authentication required\"}");
						})
						.accessDeniedHandler((request, response, accessDeniedException) -> {
							response.setStatus(HttpServletResponse.SC_FORBIDDEN);
							response.setContentType(MediaType.APPLICATION_JSON_VALUE);
							response.getWriter().write("{\"status\":403,\"error\":\"Forbidden\",\"message\":\"Insufficient permissions for this action\"}");
						})
				);

		return http.build();
	}

	@Bean
	public SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
		return configuration.getAuthenticationManager();
	}
}
