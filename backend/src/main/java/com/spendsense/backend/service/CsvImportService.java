package com.spendsense.backend.service;

import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;
import com.spendsense.backend.dto.request.CsvMappingRequest;
import com.spendsense.backend.dto.response.CsvPreviewResponse;

public interface CsvImportService {
    CsvPreviewResponse upload(MultipartFile file);
    CsvPreviewResponse preview(UUID id);
    CsvPreviewResponse map(UUID id, CsvMappingRequest mapping);
    void cancel(UUID id);
}
