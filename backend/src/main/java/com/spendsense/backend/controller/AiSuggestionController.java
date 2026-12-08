package com.spendsense.backend.controller;

import java.util.UUID;
import org.springframework.web.bind.annotation.*;
import com.spendsense.backend.dto.response.AiSuggestionResponse;
import com.spendsense.backend.service.impl.AiSuggestionService;

@RestController
@RequestMapping("/api/v1/transactions")
public class AiSuggestionController {
    private final AiSuggestionService service;
    public AiSuggestionController(AiSuggestionService service){this.service=service;}
    @PostMapping("/{id}/ai-suggestion")
    public AiSuggestionResponse suggest(@PathVariable UUID id){return service.suggest(id);}
}
