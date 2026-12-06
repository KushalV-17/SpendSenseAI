package com.spendsense.backend.repository;

import java.util.UUID;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.spendsense.backend.entity.UserAccount;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {
	@org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from UserAccount u where u.id = :id")
    Optional<UserAccount> lockById(@org.springframework.data.repository.query.Param("id") UUID id);
    Optional<UserAccount> findByEmail(String email);
}
