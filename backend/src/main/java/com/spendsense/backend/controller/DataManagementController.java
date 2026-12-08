package com.spendsense.backend.controller;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import com.spendsense.backend.service.impl.DataManagementService;
import com.spendsense.backend.service.impl.DataManagementService.*;
import com.spendsense.backend.dto.request.ResetDataRequest;

@RestController
@RequestMapping("/api/v1/data")
public class DataManagementController {
    private final DataManagementService service;
    public DataManagementController(DataManagementService service){this.service=service;}
    @GetMapping("/export") public ResponseEntity<LedgerExport> export(@RequestParam(required=false)@DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false)@DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to){
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"spendsense-ledger.json\"").body(service.export(from,to));
    }
    @GetMapping("/status") public DataStatus status(){return service.status();}
    @PostMapping("/reset") public DataStatus reset(@Valid @RequestBody ResetDataRequest request){return service.reset(request);}
}
