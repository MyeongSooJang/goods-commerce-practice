package com.goods.product.application.service;

import com.goods.product.application.dto.CategoryCreateCommand;
import com.goods.product.common.exception.SellerCannotCreateRootCategoryException;
import com.goods.product.domain.entity.Category;
import com.goods.product.domain.repository.CategoryRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class CategoryCreateService {

    private final CategoryRepository categoryRepository;

    public Category createCategory(CategoryCreateCommand command) {
        if (command.parentId() == null) {
            return buildRootCategory(command);
        }
        return buildChildCategoryByAdmin(command);
    }

    public Category createCategoryBySeller(String sellerId, CategoryCreateCommand command) {
        validateSellerCanCreateCategory(command);

        Category parent = categoryRepository.findById(command.parentId());
        Category category = Category.createChild(
                parent,
                UUID.fromString(sellerId),
                command.name(),
                command.description(),
                command.sortOrder()
        );

        return categoryRepository.save(category);
    }

    private Category buildRootCategory(CategoryCreateCommand command) {
        Category category = Category.createRoot(
                command.name(),
                command.description(),
                command.sortOrder()
        );
        return categoryRepository.save(category);
    }

    private Category buildChildCategoryByAdmin(CategoryCreateCommand command) {
        Category parent = categoryRepository.findById(command.parentId());
        Category category = Category.createChildByAdmin(
                parent,
                command.name(),
                command.description(),
                command.sortOrder()
        );
        return categoryRepository.save(category);
    }

    private void validateSellerCanCreateCategory(CategoryCreateCommand command) {
        if (command.parentId() == null) {
            throw new SellerCannotCreateRootCategoryException();
        }
    }
}
