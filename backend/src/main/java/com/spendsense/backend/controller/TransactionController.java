package com.spendsense.backend.controller;

import com.spendsense.backend.dto.response.TransactionPageResponse;
import com.spendsense.backend.dto.request.TransactionFilter;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.UUID;
import com.spendsense.backend.dto.request.UpdateTransactionRequest;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.spendsense.backend.dto.request.CreateTransactionRequest;
import com.spendsense.backend.dto.response.TransactionResponse;
import com.spendsense.backend.service.TransactionService;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

	private final TransactionService transactionService;

	public TransactionController(TransactionService transactionService) {
		this.transactionService = transactionService;
	}

    @GetMapping
    public ResponseEntity<TransactionPageResponse> list(
            @ModelAttribute
            TransactionFilter filter) {
        return ResponseEntity.ok(transactionService.list(filter));
    }

	@PostMapping
	public ResponseEntity<TransactionResponse> create(@Valid @RequestBody CreateTransactionRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(transactionService.create(request));
	}

    @PutMapping("/{id}")
    public ResponseEntity<TransactionResponse> update(@PathVariable UUID id,
            @Valid @RequestBody UpdateTransactionRequest request) {
        return ResponseEntity.ok(transactionService.update(id, request));
    }

    @PostMapping("/{id}/category")
    public ResponseEntity<TransactionResponse> correctCategory(@PathVariable UUID id,
            @Valid @RequestBody com.spendsense.backend.dto.request.CategoryCorrectionRequest request) {
        return ResponseEntity.ok(transactionService.correctCategory(id,request));
    }
    @PostMapping("/{id}/recategorise")
    public ResponseEntity<TransactionResponse> recategorise(@PathVariable UUID id,
            @RequestBody(required=false) com.spendsense.backend.dto.request.RecategoriseRequest request) {
        return ResponseEntity.ok(transactionService.recategorise(id,request!=null&&request.overrideManual()));
    }
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        transactionService.delete(id);
        return ResponseEntity.noContent().build();
    }

	@GetMapping("/{id}")
	public ResponseEntity<TransactionResponse> findById(@PathVariable UUID id) {
		return ResponseEntity.ok(transactionService.findById(id));
	}
}
