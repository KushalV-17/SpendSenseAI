package com.spendsense.backend.repository;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.UUID;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.spendsense.backend.entity.TransactionRecord;

public interface TransactionRepository extends JpaRepository<TransactionRecord, UUID>, JpaSpecificationExecutor<TransactionRecord> {
    @EntityGraph(attributePaths = "category")
    Page<TransactionRecord> findAll(
            Specification<TransactionRecord> specification,
            Pageable pageable);

    java.util.List<TransactionRecord> findAllByOwner_IdAndTransactionDateInAndAmountIn(
        UUID owner,java.util.Collection<java.time.LocalDate> dates,java.util.Collection<java.math.BigDecimal> amounts);
	Optional<TransactionRecord> findByIdAndOwner_Id(UUID id, UUID ownerId);
}
