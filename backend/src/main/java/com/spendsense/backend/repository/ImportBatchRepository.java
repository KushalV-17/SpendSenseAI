package com.spendsense.backend.repository;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import com.spendsense.backend.entity.ImportBatch;
public interface ImportBatchRepository extends JpaRepository<ImportBatch,UUID> {
    Optional<ImportBatch> findByIdAndOwner_Id(UUID id,UUID owner);
    Optional<ImportBatch> findByOwner_IdAndIdempotencyKey(UUID owner,String key);
    Page<ImportBatch> findAllByOwner_Id(UUID owner,Pageable pageable);
    long countByOwner_IdAndStatusInAndExpiresAtAfter(UUID owner,Collection<String> status,Instant now);
    List<ImportBatch> findTop100ByStatusInAndExpiresAtBeforeOrderByCreatedAtAsc(Collection<String> status,Instant now);
}
