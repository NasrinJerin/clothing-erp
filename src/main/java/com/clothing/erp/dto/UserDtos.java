package com.clothing.erp.dto;

import com.clothing.erp.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public final class UserDtos {

	private UserDtos() {
	}

	public record UserDto(
			Long id,
			String username,
			String fullName,
			String email,
			String role,
			boolean active,
			LocalDateTime createdAt
	) {
	}

	public record CreateUserRequest(
			@NotBlank(message = "Username is required") @Size(min = 3, max = 50) String username,
			@NotBlank(message = "Full name is required") String fullName,
			@NotBlank(message = "Email is required") @Email(message = "Valid email is required") String email,
			@NotBlank(message = "Password is required") @Size(min = 6, message = "Password must be at least 6 characters") String password,
			@NotNull(message = "Role is required") Role role
	) {
	}

	public record UpdateUserStatusRequest(boolean active) {
	}
}
