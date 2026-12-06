package com.spendsense.backend.controller;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import com.spendsense.backend.dto.response.MerchantRuleResponse;
import com.spendsense.backend.service.MerchantRuleService;
@RestController
@RequestMapping("/api/v1/merchant-rules")
public class MerchantRuleController {
    private final MerchantRuleService service;
    public MerchantRuleController(MerchantRuleService service){this.service=service;}
    @GetMapping public List<MerchantRuleResponse> list(){return service.list();}
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@PathVariable UUID id){service.delete(id);}
}
