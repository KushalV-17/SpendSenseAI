package com.spendsense.backend.controller;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.spendsense.backend.dto.response.CategoryResponse;
import com.spendsense.backend.service.CategoryService;
@RestController
public class CategoryController {
    private final CategoryService service;
    public CategoryController(CategoryService service) { this.service = service; }
    @GetMapping("/api/v1/categories")
    public List<CategoryResponse> list() { return service.list(); }
}
