package com.spendsense.backend.controller;

import com.spendsense.backend.dto.response.ImportResult;
import com.spendsense.backend.dto.request.ConfirmImportRequest;
import com.spendsense.backend.dto.response.ImportHistoryResponse;
import com.spendsense.backend.dto.response.ImportBatchResponse;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import com.spendsense.backend.dto.request.CsvMappingRequest;
import com.spendsense.backend.dto.response.CsvPreviewResponse;
import com.spendsense.backend.service.CsvImportService;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/imports")
public class CsvImportController {
    private final CsvImportService service;
    public CsvImportController(CsvImportService service) { this.service = service; }
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public CsvPreviewResponse upload(@RequestPart("file") MultipartFile file) { return service.upload(file); }
    @GetMapping("/{id}/preview")
    public CsvPreviewResponse preview(@PathVariable UUID id) { return service.preview(id); }
    @PostMapping("/{id}/mapping")
    public CsvPreviewResponse map(@PathVariable UUID id, @Valid @RequestBody CsvMappingRequest mapping) {
        return service.map(id, mapping);
    }
    @PostMapping("/{id}/confirm")
    public ImportResult confirm(@PathVariable UUID id,
            @Valid @RequestBody ConfirmImportRequest request) {
        return service.confirm(id,request);
    }
    @GetMapping
    public ImportHistoryResponse history(
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {return service.history(page,size);}
    @GetMapping("/{id}")
    public ImportBatchResponse detail(@PathVariable UUID id) {return service.detail(id);}
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable UUID id) { service.cancel(id); }
}
