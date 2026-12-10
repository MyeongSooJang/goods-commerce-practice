package com.goods.ai.application.port;

import com.goods.ai.application.dto.ProductDraftAssistCommand;
import com.goods.ai.application.dto.ProductDraftAssistResult;

public interface ProductDraftGeneratorPort {

    ProductDraftAssistResult generate(ProductDraftAssistCommand command);
}
