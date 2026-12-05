package com.spendsense.backend.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import com.spendsense.backend.entity.Category;
import com.spendsense.backend.entity.TransactionRecord;
import com.spendsense.backend.entity.UserAccount;
import com.spendsense.backend.enums.CategoryType;
import com.spendsense.backend.enums.TransactionType;

@DataJpaTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:spendsense;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.driver-class-name=org.h2.Driver",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"spring.flyway.enabled=false"
})
class TransactionRepositoryTest {

	@Autowired
	private TransactionRepository transactionRepository;

	@Autowired
	private UserAccountRepository userRepository;

	@Autowired
	private CategoryRepository categoryRepository;

	@Test
	void persistsExactMoneyAndRequiredRelationships() {
		UserAccount owner = userRepository.saveAndFlush(new UserAccount());
		Category category = categoryRepository.saveAndFlush(new Category(owner, "Dining", CategoryType.EXPENSE));
		TransactionRecord transaction = new TransactionRecord(
				owner, category, LocalDate.of(2026, 11, 2), new BigDecimal("489.25"),
				TransactionType.EXPENSE, "Cafe bill");
		transactionRepository.saveAndFlush(transaction);

		TransactionRecord saved = transactionRepository.findById(transaction.getId()).orElseThrow();
		assertNotNull(saved.getId());
		assertEquals(new BigDecimal("489.25"), saved.getAmount());
		assertEquals(TransactionType.EXPENSE, saved.getType());
		assertEquals(LocalDate.of(2026, 11, 2), saved.getTransactionDate());
		assertEquals(category.getId(), saved.getCategory().getId());
	}

	@Test
	void rejectsZeroAmounts() {
		UserAccount owner = userRepository.saveAndFlush(new UserAccount());
		TransactionRecord transaction = new TransactionRecord(
				owner, LocalDate.of(2026, 11, 2), BigDecimal.ZERO,
				TransactionType.EXPENSE, "Invalid amount");

		assertThrows(DataIntegrityViolationException.class, () -> transactionRepository.saveAndFlush(transaction));
	}

	@Test
	void cannotReadAnotherOwnersTransaction() {
		UserAccount owner = userRepository.saveAndFlush(new UserAccount());
		UserAccount otherOwner = userRepository.saveAndFlush(new UserAccount());
		TransactionRecord transaction = transactionRepository.saveAndFlush(new TransactionRecord(
				owner, LocalDate.of(2026, 11, 2), new BigDecimal("10.00"), TransactionType.EXPENSE, "Private"));
		assertEquals(transaction.getId(), transactionRepository
				.findByIdAndOwner_Id(transaction.getId(), owner.getId()).orElseThrow().getId());
		org.junit.jupiter.api.Assertions.assertTrue(transactionRepository
				.findByIdAndOwner_Id(transaction.getId(), otherOwner.getId()).isEmpty());
	}
}
