package com.spendsense.backend.controller;
import org.springframework.web.bind.annotation.*;
import com.spendsense.backend.dto.request.ReportQuery;
import com.spendsense.backend.dto.response.ReportingResponse.*;
import com.spendsense.backend.service.ReportingService;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportingController {
    private final ReportingService service;
    public ReportingController(ReportingService service){this.service=service;}
    @GetMapping("/overview") public Overview overview(@ModelAttribute ReportQuery query){return service.overview(query);}
    @GetMapping("/income-breakdown") public Breakdown income(@ModelAttribute ReportQuery query){return service.income(query);}
    @GetMapping("/expense-breakdown") public Breakdown expenses(@ModelAttribute ReportQuery query){return service.expenses(query);}
    @GetMapping("/monthly-trend") public Trend trend(@ModelAttribute ReportQuery query){return service.trend(query);}
    @GetMapping("/top-merchants") public Merchants merchants(@ModelAttribute ReportQuery query,@RequestParam(defaultValue="10") int limit){return service.merchants(query,limit);}
    @GetMapping("/top-expenses") public TopExpenses topExpenses(@ModelAttribute ReportQuery query,@RequestParam(defaultValue="10") int limit){return service.topExpenses(query,limit);}
    @GetMapping("/uncategorised") public Review review(@ModelAttribute ReportQuery query){return service.review(query);}
    @GetMapping("/period-comparison") public Comparison comparison(@ModelAttribute ReportQuery query){return service.comparison(query);}
}
