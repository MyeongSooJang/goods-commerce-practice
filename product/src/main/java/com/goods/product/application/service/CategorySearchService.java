package com.goods.product.application.service;

import com.goods.product.domain.entity.Category;
import com.goods.product.domain.repository.CategoryRepository;
import com.goods.product.presentation.dto.response.CategoryResponse;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CategorySearchService {

    private final CategoryRepository categoryRepository;

    public List<CategoryResponse> getAllCategories() {
        return categoryRepository.findAll().stream()
                .map(CategoryResponse::from)
                .toList();
    }

    public CategoryResponse getCategoryById(UUID categoryId) {
        Category category = categoryRepository.findById(categoryId);
        return CategoryResponse.from(category);
    }

    public List<CategoryResponse> getCategoriesByDepth(Integer depth) {
        return categoryRepository.findByDepth(depth).stream()
                .map(CategoryResponse::from)
                .toList();
    }

    public List<CategoryResponse> getChildCategories(UUID parentId) {
        return categoryRepository.findByParentId(parentId).stream()
                .map(CategoryResponse::from)
                .toList();
    }
}
