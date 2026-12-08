package com.spendsense.backend.service.impl;

import java.util.UUID;
import com.spendsense.backend.dto.request.UpdateTransactionRequest;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.spendsense.backend.dto.request.TransactionFilter;
import com.spendsense.backend.dto.response.TransactionPageResponse;
import com.spendsense.backend.repository.TransactionSpecifications;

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
    private final com.spendsense.backend.service.CategorisationService categorisation;
    private final com.spendsense.backend.service.MerchantRuleService merchantRules;
    private final com.spendsense.backend.repository.UserAccountRepository users;
    private final MerchantNormalizer normalizer;

	public TransactionServiceImpl(
			TransactionRepository transactionRepository,
			CategoryRepository categoryRepository,
			CurrentUserProvider currentUserProvider,
			TransactionMapper transactionMapper,
            com.spendsense.backend.service.CategorisationService categorisation,
            com.spendsense.backend.service.MerchantRuleService merchantRules,
            com.spendsense.backend.repository.UserAccountRepository users,MerchantNormalizer normalizer) {
		this.transactionRepository = transactionRepository;
		this.categoryRepository = categoryRepository;
		this.currentUserProvider = currentUserProvider;
		this.transactionMapper = transactionMapper;this.categorisation=categorisation;this.merchantRules=merchantRules;this.users=users;this.normalizer=normalizer;
	}

    @Override
    @Transactional(readOnly = true)
    public TransactionPageResponse list(TransactionFilter filter) {
        int page = filter.page() == null ? 0 : filter.page();
        int size = filter.size() == null ? 20 : filter.size();
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be non-negative and size must be between 1 and 100");
        }
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "From date must not be after to date");
        }
        if(filter.currency()!=null&&!filter.currency().trim().matches("[A-Za-z]{3}"))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Currency must be a three-letter ledger code");
        if(Boolean.TRUE.equals(filter.merchantExact())&&(filter.merchant()==null||filter.merchant().isBlank()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"merchantExact requires a merchant");
        Sort sort = parseSort(filter.sort());
        UserAccount owner = currentUserProvider.getCurrentUser();
        var result = transactionRepository.findAll(TransactionSpecifications.matching(owner.getId(), filter),
                PageRequest.of(page, size, sort));
        return new TransactionPageResponse(result.getContent().stream().map(transactionMapper::toResponse).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages(),
                result.isFirst(), result.isLast());
    }

    private Sort parseSort(String value) {
        String[] parts = (value == null ? "transactionDate,desc" : value).split(",", -1);
        Map<String, String> fields = Map.of("transactionDate", "transactionDate", "amount", "amount", "createdAt", "createdAt");
        if (parts.length != 2 || !fields.containsKey(parts[0])
                || !(parts[1].equalsIgnoreCase("asc") || parts[1].equalsIgnoreCase("desc"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported sort");
        }
        return Sort.by(Sort.Direction.fromString(parts[1]), fields.get(parts[0])).and(Sort.by("id"));
    }

	@Override
	@Transactional
	public TransactionResponse create(CreateTransactionRequest request) {
		UserAccount owner = currentUserProvider.getCurrentUser();
        users.lockById(owner.getId()).orElseThrow();
		Category category = resolveCategory(request.categoryId(), owner, request.type());
		TransactionRecord transaction = new TransactionRecord(
				owner, category, request.transactionDate(), request.amount(), request.type(), request.description());
		transaction.setMerchantNormalised(blankToNull(request.merchant()));
		transaction.setAccountLabel(blankToNull(request.accountLabel()));
		transaction.setNotes(blankToNull(request.notes()));
		transaction.setCategorisationSource(category == null
				? CategorisationSource.UNRESOLVED
				: CategorisationSource.MANUAL);
        transaction.categorised(category,category==null?CategorisationSource.UNRESOLVED:CategorisationSource.MANUAL,
            category==null?null:new java.math.BigDecimal("1.000"),category==null||request.type()==TransactionType.UNKNOWN);
        categorisation.apply(transaction,false);
		return transactionMapper.toResponse(transactionRepository.save(transaction));
	}

	@Override
	@Transactional(readOnly = true)
	public TransactionResponse findById(UUID id) {
		UserAccount owner = currentUserProvider.getCurrentUser();
		TransactionRecord transaction = ownedTransaction(id, owner);
		return transactionMapper.toResponse(transaction);
	}

    @Override
    @Transactional
    public TransactionResponse update(UUID id, UpdateTransactionRequest request) {
        UserAccount owner = currentUserProvider.getCurrentUser();
        users.lockById(owner.getId()).orElseThrow();
        TransactionRecord transaction = ownedForUpdate(id, owner);
        Category category = resolveCategory(request.categoryId(), owner, request.type());
        boolean narrationChanged=!transaction.getDescriptionOriginal().equals(request.description());
        transaction.updateEditableFields(request.transactionDate(), request.amount(), request.type(),
                request.description(), category);
        transaction.setMerchantNormalised(blankToNull(request.merchant()));
        transaction.setAccountLabel(blankToNull(request.accountLabel()));
        transaction.setNotes(blankToNull(request.notes()));
        if(narrationChanged)transaction.setMerchantMatchKey(normalizer.normalise(request.description(),null).key());
        categorisation.apply(transaction,false);
        // Flush before mapping so the response includes the @PreUpdate timestamp.
        transactionRepository.flush();
        return transactionMapper.toResponse(transaction);
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        UserAccount owner = currentUserProvider.getCurrentUser();
        users.lockById(owner.getId()).orElseThrow();
        transactionRepository.delete(ownedForUpdate(id, owner));
    }

    @Override
    @Transactional
    public TransactionResponse correctCategory(UUID id,com.spendsense.backend.dto.request.CategoryCorrectionRequest request) {
        UserAccount owner=currentUserProvider.getCurrentUser();users.lockById(owner.getId()).orElseThrow();
        TransactionRecord transaction=ownedForUpdate(id,owner);
        Category category=resolveCategory(request.categoryId(),owner,transaction.getType());
        String matchKey=transaction.getMerchantMatchKey();
        if(matchKey==null)matchKey=normalizer.normalise(transaction.getDescriptionOriginal(),null).key();
        if(matchKey==null)matchKey=normalizer.normalise(transaction.getDescriptionOriginal(),transaction.getMerchantNormalised()).key();
        var merchant=normalizer.normalise(transaction.getDescriptionOriginal(),request.merchant()==null?transaction.getMerchantNormalised():request.merchant());
        if(matchKey==null)matchKey=merchant.key();
        transaction.setMerchantMatchKey(matchKey);
        transaction.setMerchantNormalised(merchant.display());
        transaction.categorised(category,category==null?CategorisationSource.UNRESOLVED:CategorisationSource.MANUAL,
            category==null?null:new java.math.BigDecimal("1.000"),category==null||transaction.getType()==TransactionType.UNKNOWN);
        if(request.saveRule())merchantRules.save(owner,matchKey,merchant.display(),transaction.getType(),category);
        transactionRepository.flush();return transactionMapper.toResponse(transaction);
    }
    @Override
    @Transactional
    public TransactionResponse recategorise(UUID id,boolean overrideManual) {
        UserAccount owner=currentUserProvider.getCurrentUser();users.lockById(owner.getId()).orElseThrow();
        TransactionRecord transaction=ownedForUpdate(id,owner);categorisation.apply(transaction,overrideManual);
        transactionRepository.flush();return transactionMapper.toResponse(transaction);
    }
    private TransactionRecord ownedForUpdate(UUID id,UserAccount owner){return transactionRepository.lockOwned(id,owner.getId()).orElseThrow(()->new ResourceNotFoundException("Transaction not found"));}

    private TransactionRecord ownedTransaction(UUID id, UserAccount owner) {
        return transactionRepository.findByIdAndOwner_Id(id, owner.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found"));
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
