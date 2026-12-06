package com.spendsense.backend.mapper;

import org.springframework.stereotype.Component;

import com.spendsense.backend.dto.response.TransactionResponse;
import com.spendsense.backend.entity.TransactionRecord;

@Component
public class TransactionMapper {

	public TransactionResponse toResponse(TransactionRecord transaction) {
		return new TransactionResponse(
				transaction.getId(),
				transaction.getTransactionDate(),
				transaction.getAmount(),
				transaction.getCurrency(),
				transaction.getType(),
				transaction.getDescriptionOriginal(),
				transaction.getMerchantNormalised(),
				transaction.getCategory() == null ? null : transaction.getCategory().getId(),
				transaction.getCategory() == null ? null : transaction.getCategory().getName(),
				transaction.getCategorisationSource(),
				transaction.isNeedsReview(),
				transaction.getSource(),
				transaction.getAccountLabel(),
				transaction.getNotes(),
				transaction.getCreatedAt(),
				transaction.getUpdatedAt(),transaction.getCategorisationConfidence(),
                transaction.getCategory()!=null && transaction.getCategorisationSource()==com.spendsense.backend.enums.CategorisationSource.MANUAL);
	}
}
