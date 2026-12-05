package com.spendsense.backend.repository;

import java.util.UUID;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.spendsense.backend.entity.TransactionRecord;

public interface TransactionRepository extends JpaRepository<TransactionRecord, UUID> {
	Optional<TransactionRecord> findByIdAndOwner_Id(UUID id, UUID ownerId);
}
