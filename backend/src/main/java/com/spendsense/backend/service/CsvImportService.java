package com.spendsense.backend.service;

import com.spendsense.backend.dto.response.ImportResult;
import com.spendsense.backend.dto.request.ConfirmImportRequest;
import com.spendsense.backend.dto.response.ImportHistoryResponse;
import com.spendsense.backend.dto.response.ImportBatchResponse;

import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;
import com.spendsense.backend.dto.request.CsvMappingRequest;
import com.spendsense.backend.dto.response.CsvPreviewResponse;

public interface CsvImportService {
    CsvPreviewResponse upload(MultipartFile file);
    CsvPreviewResponse preview(UUID id);
    CsvPreviewResponse map(UUID id, CsvMappingRequest mapping);
    void cancel(UUID id);
    ImportResult confirm(UUID id,ConfirmImportRequest request);
    ImportHistoryResponse history(int page,int size);
    ImportBatchResponse detail(UUID id);
}
