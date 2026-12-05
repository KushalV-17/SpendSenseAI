package com.spendsense.backend.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.spendsense.backend.dto.request.CreateTransactionRequest;
import com.spendsense.backend.dto.response.TransactionResponse;
import com.spendsense.backend.entity.Category;
import com.spendsense.backend.entity.TransactionRecord;
import com.spendsense.backend.entity.UserAccount;
import com.spendsense.backend.enums.CategorisationSource;
import com.spendsense.backend.enums.CategoryType;
import com.spendsense.backend.enums.TransactionType;
import com.spendsense.backend.exception.BusinessRuleException;
import com.spendsense.backend.exception.ResourceNotFoundException;
import com.spendsense.backend.mapper.TransactionMapper;
import com.spendsense.backend.repository.CategoryRepository;
import com.spendsense.backend.repository.TransactionRepository;
import com.spendsense.backend.service.CurrentUserProvider;
import com.spendsense.backend.service.TransactionService;

@Service
public class TransactionServiceImpl implements TransactionService {

	private final TransactionRepository transactionRepository;
	private final CategoryRepository categoryRepository;
	private final CurrentUserProvider currentUserProvider;
	private final TransactionMapper transactionMapper;

	public TransactionServiceImpl(
			TransactionRepository transactionRepository,
			CategoryRepository categoryRepository,
			CurrentUserProvider currentUserProvider,
			TransactionMapper transactionMapper) {
		this.transactionRepository = transactionRepository;
		this.categoryRepository = categoryRepository;
		this.currentUserProvider = currentUserProvider;
		this.transactionMapper = transactionMapper;
	}

	@Override
	@Transactional
	public TransactionResponse create(CreateTransactionRequest request) {
		UserAccount owner = currentUserProvider.getCurrentUser();
		Category category = resolveCategory(request.categoryId(), owner, request.type());
		TransactionRecord transaction = new TransactionRecord(
				owner, category, request.transactionDate(), request.amount(), request.type(), request.description().trim());
		transaction.setMerchantNormalised(blankToNull(request.merchant()));
		transaction.setAccountLabel(blankToNull(request.accountLabel()));
		transaction.setNotes(blankToNull(request.notes()));
		transaction.setCategorisationSource(category == null
				? CategorisationSource.UNRESOLVED
				: CategorisationSource.MANUAL);
		transaction.setNeedsReview(category == null || request.type() == TransactionType.UNKNOWN);
		return transactionMapper.toResponse(transactionRepository.save(transaction));
	}

	@Override
	@Transactional(readOnly = true)
	public TransactionResponse findById(UUID id) {
		UserAccount owner = currentUserProvider.getCurrentUser();
		TransactionRecord transaction = transactionRepository.findByIdAndOwner_Id(id, owner.getId())
				.orElseThrow(() -> new ResourceNotFoundException("Transaction not found"));
		return transactionMapper.toResponse(transaction);
	}

	private Category resolveCategory(UUID categoryId, UserAccount owner, TransactionType transactionType) {
		if (categoryId == null) {
			return null;
		}
		Category category = categoryRepository.findById(categoryId)
				.filter(candidate -> candidate.getOwner() == null || candidate.getOwner().getId().equals(owner.getId()))
				.orElseThrow(() -> new ResourceNotFoundException("Category not found"));
		if (category.isArchived()) {
			throw new BusinessRuleException("Archived categories cannot be assigned to a transaction");
		}
		if (transactionType == TransactionType.INCOME && category.getType() == CategoryType.EXPENSE) {
			throw new BusinessRuleException("Income transactions require an income-compatible category");
		}
		if (transactionType == TransactionType.EXPENSE && category.getType() == CategoryType.INCOME) {
			throw new BusinessRuleException("Expense transactions require an expense-compatible category");
		}
		return category;
	}

	private String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}
}
