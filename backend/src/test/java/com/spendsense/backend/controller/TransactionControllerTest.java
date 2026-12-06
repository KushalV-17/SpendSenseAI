package com.spendsense.backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.spendsense.backend.dto.request.CreateTransactionRequest;
import com.spendsense.backend.dto.response.TransactionResponse;
import com.spendsense.backend.enums.CategorisationSource;
import com.spendsense.backend.enums.TransactionSource;
import com.spendsense.backend.enums.TransactionType;
import com.spendsense.backend.exception.ResourceNotFoundException;
import com.spendsense.backend.service.TransactionService;

@WebMvcTest(TransactionController.class)
class TransactionControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private TransactionService transactionService;

	@Test
	void createsTransactionAndReturnsCreatedStatus() throws Exception {
		UUID id = UUID.fromString("b4a5a0c5-3fe6-48ce-b76b-909ff12cbde3");
		TransactionResponse response = response(id);
		when(transactionService.create(any(CreateTransactionRequest.class))).thenReturn(response);

		mockMvc.perform(post("/api/v1/transactions")
					.contentType("application/json")
					.content("""
						{"transactionDate":"2026-11-02","amount":489.25,"type":"EXPENSE","description":"Cafe bill"}
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(id.toString()))
				.andExpect(jsonPath("$.amount").value(489.25))
				.andExpect(jsonPath("$.type").value("EXPENSE"));
	}

	@Test
	void rejectsZeroAmountBeforeCallingService() throws Exception {
		mockMvc.perform(post("/api/v1/transactions")
					.contentType("application/json")
					.content("""
						{"transactionDate":"2026-11-02","amount":0,"type":"EXPENSE","description":"Cafe bill"}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.amount").exists());

		verify(transactionService, never()).create(any(CreateTransactionRequest.class));
	}

	@Test
	void returnsNotFoundWhenTransactionIsNotOwnedOrMissing() throws Exception {
		UUID id = UUID.fromString("b4a5a0c5-3fe6-48ce-b76b-909ff12cbde3");
		when(transactionService.findById(id)).thenThrow(new ResourceNotFoundException("Transaction not found"));

		mockMvc.perform(get("/api/v1/transactions/{id}", id))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Transaction not found"));
	}

	private TransactionResponse response(UUID id) {
		return new TransactionResponse(id, LocalDate.of(2026, 11, 2), new BigDecimal("489.25"), "INR",
				TransactionType.EXPENSE, "Cafe bill", null, null, null,
				CategorisationSource.UNRESOLVED, true, TransactionSource.MANUAL, null, null,
				Instant.parse("2026-11-02T10:00:00Z"), Instant.parse("2026-11-02T10:00:00Z"), null, false);
	}

	@Test
	void rejectsMalformedJsonAsBadRequest() throws Exception {
		mockMvc.perform(post("/api/v1/transactions").contentType("application/json").content("{"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void rejectsInvalidTransactionIdAsBadRequest() throws Exception {
		mockMvc.perform(get("/api/v1/transactions/not-a-uuid"))
				.andExpect(status().isBadRequest());
	}
}
