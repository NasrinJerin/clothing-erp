package com.clothing.erp.security;

import com.clothing.erp.entity.AppUser;
import com.clothing.erp.repository.AppUserRepository;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ErpUserDetailsService implements UserDetailsService {

	private final AppUserRepository userRepository;

	public ErpUserDetailsService(AppUserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@Override
	public UserDetails loadUserByUsername(String usernameOrEmail) throws UsernameNotFoundException {
		String key = usernameOrEmail == null ? "" : usernameOrEmail.trim();
		AppUser appUser = userRepository.findByUsernameIgnoreCase(key)
				.or(() -> userRepository.findByEmailIgnoreCase(key))
				.orElseThrow(() -> new UsernameNotFoundException("User not found: " + key));

		return User.builder()
				.username(appUser.getUsername())
				.password(appUser.getPasswordHash())
				.disabled(!appUser.isActive())
				.authorities(List.of(new SimpleGrantedAuthority("ROLE_" + appUser.getRole().name())))
				.build();
	}
}
