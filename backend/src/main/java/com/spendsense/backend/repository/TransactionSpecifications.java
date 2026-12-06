package com.spendsense.backend.repository;

import java.util.ArrayList;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;
import com.spendsense.backend.dto.request.TransactionFilter;
import com.spendsense.backend.entity.TransactionRecord;
import jakarta.persistence.criteria.Predicate;

public final class TransactionSpecifications {
    private TransactionSpecifications() {}

    public static Specification<TransactionRecord> matching(UUID ownerId, TransactionFilter filter) {
        return (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();
            predicates.add(cb.equal(root.get("owner").get("id"), ownerId));
            if (filter.currency()!=null) predicates.add(cb.equal(root.get("currency"),filter.currency().trim().toUpperCase(Locale.ROOT)));
            if (filter.merchantMissing()!=null) {
                Predicate missing=cb.or(cb.isNull(root.get("merchantNormalised")),cb.equal(cb.trim(root.get("merchantNormalised")),""));
                predicates.add(filter.merchantMissing()?missing:cb.not(missing));
            }
            if (filter.from() != null) predicates.add(cb.greaterThanOrEqualTo(root.get("transactionDate"), filter.from()));
            if (filter.to() != null) predicates.add(cb.lessThanOrEqualTo(root.get("transactionDate"), filter.to()));
            if (filter.type() != null) predicates.add(cb.equal(root.get("type"), filter.type()));
            if (filter.categoryId() != null) predicates.add(cb.equal(root.get("category").get("id"), filter.categoryId()));
            if (filter.uncategorised() != null) predicates.add(filter.uncategorised() ? cb.isNull(root.get("category")) : cb.isNotNull(root.get("category")));
            if (filter.source() != null) predicates.add(cb.equal(root.get("source"), filter.source()));
            if (filter.needsReview() != null) predicates.add(cb.equal(root.get("needsReview"), filter.needsReview()));
            if (hasText(filter.merchant())) {
                if(Boolean.TRUE.equals(filter.merchantExact()))predicates.add(cb.equal(cb.lower(cb.trim(root.get("merchantNormalised"))),cb.lower(cb.literal(filter.merchant().trim()))));
                else predicates.add(cb.like(cb.lower(root.get("merchantNormalised")), pattern(filter.merchant()), '\\'));
            }
            if (hasText(filter.search())) {
                String pattern = pattern(filter.search());
                predicates.add(cb.or(
                    cb.like(cb.lower(root.get("descriptionOriginal")), pattern, '\\'),
                    cb.like(cb.lower(root.get("merchantNormalised")), pattern, '\\')));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static boolean hasText(String text) { return text != null && !text.isBlank(); }

    private static String pattern(String text) {
        return "%" + text.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
