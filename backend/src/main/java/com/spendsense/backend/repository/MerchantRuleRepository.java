package com.spendsense.backend.repository;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import com.spendsense.backend.entity.MerchantRule;
import com.spendsense.backend.enums.TransactionType;
public interface MerchantRuleRepository extends JpaRepository<MerchantRule,UUID> {
    @EntityGraph(attributePaths="category")
    List<MerchantRule> findAllByOwner_IdOrderByMerchantKeyAscTypeAsc(UUID owner);
    Optional<MerchantRule> findByOwner_IdAndMerchantKeyAndType(UUID owner,String merchant,TransactionType type);
    Optional<MerchantRule> findByIdAndOwner_Id(UUID id,UUID owner);
    long countByOwner_Id(UUID owner);
}
