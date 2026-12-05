package com.spendsense.backend.service;

import java.util.UUID;

import com.spendsense.backend.dto.request.CreateTransactionRequest;
import com.spendsense.backend.dto.response.TransactionResponse;

public interface TransactionService {
	TransactionResponse create(CreateTransactionRequest request);
	TransactionResponse findById(UUID id);
}
