package com.goods.product.application.service;

import com.goods.product.application.dto.CategoryUpdateCommand;
import com.goods.product.domain.entity.Category;
import com.goods.product.domain.repository.CategoryRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class CategoryUpdateService {

    private final CategoryRepository categoryRepository;

    public Category updateCategory(
            UUID categoryId,
            CategoryUpdateCommand command
    ) {
        Category category = categoryRepository.findById(categoryId);
        category.update(
                command.name(),
                command.description(),
                command.sortOrder()
        );
        return category;
    }

    public Category updateCategoryBySeller(
            UUID categoryId,
            String sellerId,
            CategoryUpdateCommand command
    ) {
        Category category = categoryRepository.findById(categoryId);
        category.validateSeller(UUID.fromString(sellerId));
        category.update(
                command.name(),
                command.description(),
                command.sortOrder()
        );
        return category;
    }
}
