package com.spendsense.backend.service.impl;

import org.springframework.stereotype.Service;

import com.spendsense.backend.entity.UserAccount;
import com.spendsense.backend.exception.ResourceNotFoundException;
import com.spendsense.backend.repository.UserAccountRepository;
import com.spendsense.backend.service.CurrentUserProvider;

@Service
public class LocalUserProvider implements CurrentUserProvider {

	private static final String LOCAL_USER_EMAIL = "local@spendsense.invalid";

	private final UserAccountRepository userAccountRepository;

	public LocalUserProvider(UserAccountRepository userAccountRepository) {
		this.userAccountRepository = userAccountRepository;
	}

	@Override
	public UserAccount getCurrentUser() {
		return userAccountRepository.findByEmail(LOCAL_USER_EMAIL)
				.orElseThrow(() -> new ResourceNotFoundException("Local development user is missing"));
	}
}
