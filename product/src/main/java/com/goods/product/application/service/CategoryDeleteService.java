package com.goods.product.application.service;

import com.goods.product.common.exception.CategoryHasChildrenException;
import com.goods.product.domain.entity.Category;
import com.goods.product.domain.repository.CategoryRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class CategoryDeleteService {

    private final CategoryRepository categoryRepository;

    public void deleteCategory(UUID categoryId) {
        if (categoryRepository.hasChildren(categoryId)) {
            throw new CategoryHasChildrenException();
        }

        Category category = categoryRepository.findById(categoryId);
        category.delete();
    }
}
