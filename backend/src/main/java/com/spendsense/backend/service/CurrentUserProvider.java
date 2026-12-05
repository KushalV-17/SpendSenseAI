package com.spendsense.backend.service;

import com.spendsense.backend.entity.UserAccount;

public interface CurrentUserProvider {
	UserAccount getCurrentUser();
}
