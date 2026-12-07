package com.clothing.erp.controller;

import com.clothing.erp.dto.UserDtos.CreateUserRequest;
import com.clothing.erp.dto.UserDtos.UpdateUserStatusRequest;
import com.clothing.erp.dto.UserDtos.UserDto;
import com.clothing.erp.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {

	private final UserService userService;

	public UserController(UserService userService) {
		this.userService = userService;
	}

	@GetMapping
	public List<UserDto> listUsers() {
		return userService.listUsers();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public UserDto createUser(@Valid @RequestBody CreateUserRequest request) {
		return userService.createUser(request);
	}

	@PatchMapping("/{id}/status")
	public UserDto updateStatus(@PathVariable Long id,
	                            @RequestBody UpdateUserStatusRequest request,
	                            Authentication auth) {
		return userService.updateActiveStatus(id, request.active(), auth.getName());
	}
}
