package com.spendsense.backend.service.impl;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.spendsense.backend.dto.response.CategoryResponse;
import com.spendsense.backend.repository.CategoryRepository;
import com.spendsense.backend.service.CategoryService;
import com.spendsense.backend.service.CurrentUserProvider;
@Service
public class CategoryServiceImpl implements CategoryService {
    private final CategoryRepository categories;
    private final CurrentUserProvider user;
    public CategoryServiceImpl(CategoryRepository categories, CurrentUserProvider user) {
        this.categories = categories; this.user = user;
    }
    @Transactional(readOnly = true)
    public List<CategoryResponse> list() {
        return categories.findAvailableForOwner(user.getCurrentUser().getId()).stream()
            .map(c -> new CategoryResponse(c.getId(), c.getName(), c.getType())).toList();
    }
}
