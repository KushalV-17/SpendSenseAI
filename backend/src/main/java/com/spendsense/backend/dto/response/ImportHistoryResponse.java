package com.spendsense.backend.dto.response;
import java.util.List;
public record ImportHistoryResponse(List<ImportBatchResponse> content,int page,int size,long totalElements,int totalPages) {}
