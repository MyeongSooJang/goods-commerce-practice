package com.goods.product.application.service;

import com.goods.product.domain.entity.Category;
import com.goods.product.domain.repository.CategoryRepository;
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

    public List<Category> getAllCategories() {
        return categoryRepository.findAll();
    }

    public Category getCategoryById(UUID categoryId) {
        return categoryRepository.findById(categoryId);
    }

    public List<Category> getCategoriesByDepth(Integer depth) {
        return categoryRepository.findByDepth(depth);
    }

    public List<Category> getChildCategories(UUID parentId) {
        return categoryRepository.findByParentId(parentId);
    }
}
