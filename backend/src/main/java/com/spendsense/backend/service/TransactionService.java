package com.spendsense.backend.service;

import com.spendsense.backend.dto.response.TransactionPageResponse;
import com.spendsense.backend.dto.request.TransactionFilter;

import java.util.UUID;
import com.spendsense.backend.dto.request.UpdateTransactionRequest;

import com.spendsense.backend.dto.request.CreateTransactionRequest;
import com.spendsense.backend.dto.response.TransactionResponse;

public interface TransactionService {
    TransactionPageResponse list(
            TransactionFilter filter);
	TransactionResponse update(UUID id, UpdateTransactionRequest request);
	void delete(UUID id);
    TransactionResponse correctCategory(UUID id,com.spendsense.backend.dto.request.CategoryCorrectionRequest request);
    TransactionResponse recategorise(UUID id,boolean overrideManual);
	TransactionResponse create(CreateTransactionRequest request);
	TransactionResponse findById(UUID id);
}
