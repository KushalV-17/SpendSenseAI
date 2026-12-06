package com.spendsense.backend.service;
import com.spendsense.backend.dto.request.ReportQuery;
import com.spendsense.backend.dto.response.ReportingResponse.*;
public interface ReportingService {
    Overview overview(ReportQuery query);
    Breakdown income(ReportQuery query);
    Breakdown expenses(ReportQuery query);
    Trend trend(ReportQuery query);
    Merchants merchants(ReportQuery query,int limit);
    TopExpenses topExpenses(ReportQuery query,int limit);
    Review review(ReportQuery query);
    Comparison comparison(ReportQuery query);
}
