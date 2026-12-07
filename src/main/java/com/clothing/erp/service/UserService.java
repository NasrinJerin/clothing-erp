package com.clothing.erp.service;

import com.clothing.erp.dto.UserDtos.CreateUserRequest;
import com.clothing.erp.dto.UserDtos.UserDto;
import com.clothing.erp.entity.AppUser;
import com.clothing.erp.exception.BadRequestException;
import com.clothing.erp.exception.ResourceNotFoundException;
import com.clothing.erp.repository.AppUserRepository;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserService {

	private final AppUserRepository userRepository;
	private final PasswordEncoder passwordEncoder;

	public UserService(AppUserRepository userRepository, PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional(readOnly = true)
	public List<UserDto> listUsers() {
		return userRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
				.map(this::toUserDto)
				.toList();
	}

	@Transactional
	public UserDto createUser(CreateUserRequest request) {
		String username = request.username().trim().toLowerCase();
		String email = request.email().trim().toLowerCase();
		if (userRepository.existsByUsernameIgnoreCase(username)) {
			throw new BadRequestException("Username already exists: " + username);
		}
		if (userRepository.existsByEmailIgnoreCase(email)) {
			throw new BadRequestException("Email already exists: " + email);
		}

		AppUser user = new AppUser();
		user.setUsername(username);
		user.setFullName(request.fullName().trim());
		user.setEmail(email);
		user.setPasswordHash(passwordEncoder.encode(request.password()));
		user.setRole(request.role());
		user.setActive(true);

		return toUserDto(userRepository.save(user));
	}

	@Transactional
	public UserDto updateActiveStatus(Long id, boolean active, String currentUsername) {
		AppUser user = userRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
		if (!active && user.getUsername().equalsIgnoreCase(currentUsername)) {
			throw new BadRequestException("You cannot deactivate your own admin account.");
		}
		user.setActive(active);
		return toUserDto(userRepository.save(user));
	}

	private UserDto toUserDto(AppUser u) {
		return new UserDto(
				u.getId(),
				u.getUsername(),
				u.getFullName(),
				u.getEmail(),
				u.getRole().name(),
				u.isActive(),
				u.getCreatedAt()
		);
	}
}
