package com.spendsense.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import com.spendsense.backend.entity.Category;
import com.spendsense.backend.enums.CategoryType;
import com.spendsense.backend.exception.BusinessRuleException;
import com.spendsense.backend.exception.ResourceNotFoundException;

import com.spendsense.backend.dto.request.CreateTransactionRequest;
import com.spendsense.backend.dto.response.TransactionResponse;
import com.spendsense.backend.entity.TransactionRecord;
import com.spendsense.backend.entity.UserAccount;
import com.spendsense.backend.enums.CategorisationSource;
import com.spendsense.backend.enums.TransactionType;
import com.spendsense.backend.mapper.TransactionMapper;
import com.spendsense.backend.repository.CategoryRepository;
import com.spendsense.backend.repository.TransactionRepository;
import com.spendsense.backend.service.impl.TransactionServiceImpl;

class TransactionServiceImplTest {

	@Mock
	private TransactionRepository transactionRepository;

	@Mock
	private CategoryRepository categoryRepository;

	@Mock
	private CurrentUserProvider currentUserProvider;

	private TransactionServiceImpl transactionService;
    private com.spendsense.backend.repository.UserAccountRepository users;

	@BeforeEach
	void setUp() {
		MockitoAnnotations.openMocks(this);
		users=org.mockito.Mockito.mock(com.spendsense.backend.repository.UserAccountRepository.class);
        org.mockito.Mockito.when(users.lockById(org.mockito.ArgumentMatchers.nullable(UUID.class))).thenReturn(Optional.of(new UserAccount()));
        transactionService = new TransactionServiceImpl(
				transactionRepository, categoryRepository, currentUserProvider, new TransactionMapper(),
                org.mockito.Mockito.mock(CategorisationService.class),org.mockito.Mockito.mock(MerchantRuleService.class),
                users,new com.spendsense.backend.service.impl.MerchantNormalizer());
	}

	@Test
	void createsManualTransactionAsPositiveExpense() {
		UserAccount owner = org.mockito.Mockito.mock(UserAccount.class);
		when(currentUserProvider.getCurrentUser()).thenReturn(owner);
		when(transactionRepository.save(any(TransactionRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));
		CreateTransactionRequest request = new CreateTransactionRequest(
				LocalDate.of(2026, 11, 2), new BigDecimal("489.25"), TransactionType.EXPENSE,
				" Cafe bill ", null, null, null, null);

		TransactionResponse response = transactionService.create(request);

		assertEquals(" Cafe bill ", response.description());
		assertEquals(new BigDecimal("489.25"), response.amount());
		assertEquals(CategorisationSource.UNRESOLVED, response.categorisationSource());
		assertTrue(response.needsReview());
		ArgumentCaptor<TransactionRecord> saved = ArgumentCaptor.forClass(TransactionRecord.class);
		verify(transactionRepository).save(saved.capture());
		assertEquals(TransactionType.EXPENSE, saved.getValue().getType());
		assertEquals(owner, saved.getValue().getOwner());
	}

	@Test
	void getByIdIsScopedToCurrentOwner() {
		UUID id = UUID.randomUUID();
		UUID ownerId = UUID.randomUUID();
		UserAccount owner = org.mockito.Mockito.mock(UserAccount.class);
		when(owner.getId()).thenReturn(ownerId);
		when(currentUserProvider.getCurrentUser()).thenReturn(owner);
		TransactionRecord transaction = new TransactionRecord(
				owner, LocalDate.of(2026, 11, 2), new BigDecimal("10.00"),
				TransactionType.INCOME, "Salary");
		when(transactionRepository.findByIdAndOwner_Id(id, ownerId)).thenReturn(Optional.of(transaction));

		transactionService.findById(id);

		verify(transactionRepository).findByIdAndOwner_Id(id, ownerId);
	}

	@Test
	void rejectsIncomeCategoryForExpense() {
		UserAccount owner = org.mockito.Mockito.mock(UserAccount.class);
		when(currentUserProvider.getCurrentUser()).thenReturn(owner);
		UUID categoryId = UUID.randomUUID();
		when(categoryRepository.findById(categoryId)).thenReturn(Optional.of(new Category(null, "Salary", CategoryType.INCOME)));
		org.junit.jupiter.api.Assertions.assertThrows(BusinessRuleException.class,
				() -> transactionService.create(request(categoryId)));
		verify(transactionRepository, org.mockito.Mockito.never()).save(any());
	}

	@Test
	void rejectsAnotherOwnersCategory() {
		UserAccount owner = org.mockito.Mockito.mock(UserAccount.class);
		UserAccount otherOwner = org.mockito.Mockito.mock(UserAccount.class);
		when(owner.getId()).thenReturn(UUID.randomUUID());
		when(otherOwner.getId()).thenReturn(UUID.randomUUID());
		when(currentUserProvider.getCurrentUser()).thenReturn(owner);
		UUID categoryId = UUID.randomUUID();
		when(categoryRepository.findById(categoryId)).thenReturn(Optional.of(new Category(otherOwner, "Private", CategoryType.EXPENSE)));
		org.junit.jupiter.api.Assertions.assertThrows(ResourceNotFoundException.class,
				() -> transactionService.create(request(categoryId)));
		verify(transactionRepository, org.mockito.Mockito.never()).save(any());
	}

	private CreateTransactionRequest request(UUID categoryId) {
		return new CreateTransactionRequest(LocalDate.of(2026, 11, 2), new BigDecimal("10.00"),
				TransactionType.EXPENSE, "Groceries", null, categoryId, null, null);
	}
}
