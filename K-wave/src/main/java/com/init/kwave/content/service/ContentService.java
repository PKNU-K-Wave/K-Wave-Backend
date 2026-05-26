package com.init.kwave.content.service;

import com.init.kwave.content.dto.CategoryResponse;
import com.init.kwave.content.dto.ContentRelationResponse;
import com.init.kwave.content.dto.ContentResponse;
import com.init.kwave.content.dto.SubcategoryResponse;
import com.init.kwave.content.entity.Category;
import com.init.kwave.content.entity.CategoryTranslation;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.entity.SubcategoryTranslation;
import com.init.kwave.content.repository.CategoryTranslationRepository;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.content.repository.SubcategoryTranslationRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ContentService {

    private final ContentRepository contentRepository;
    private final ContentTranslationRepository contentTranslationRepository;
    private final ContentRelationRepository contentRelationRepository;
    private final CategoryTranslationRepository categoryTranslationRepository;
    private final SubcategoryTranslationRepository subcategoryTranslationRepository;

    public ContentResponse getContent(Integer contentId, String language) {
        log.debug("콘텐츠 조회 요청: contentId={}, language={}", contentId, language);

        Content content = contentRepository.findById(contentId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Content not found: " + contentId));

        ContentTranslation translation = contentTranslationRepository
                .findByContentIdAndLanguage(contentId, language)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Content translation not found: contentId=" + contentId
                                + ", language=" + language));

        SubcategoryResponse subcategoryResponse = buildSubcategoryResponse(
                content.getSubcategory(), language);

        List<ContentRelationResponse> relations = contentRelationRepository
                .findAllByContentId(contentId)
                .stream()
                .map(this::toRelationResponse)
                .toList();

        return new ContentResponse(
                content.getContentId(),
                translation.getTitle(),
                translation.getDescription(),
                subcategoryResponse,
                relations
        );
    }

    private SubcategoryResponse buildSubcategoryResponse(Subcategory subcategory, String language) {
        SubcategoryTranslation subTranslation = subcategoryTranslationRepository
                .findBySubcategoryIdAndLanguage(subcategory.getSubcategoryId(), language)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Subcategory translation not found: subcategoryId="
                                + subcategory.getSubcategoryId() + ", language=" + language));

        return new SubcategoryResponse(
                subcategory.getSubcategoryId(),
                subcategory.getCode(),
                subTranslation.getName(),
                buildCategoryResponse(subcategory.getCategory(), language)
        );
    }

    private CategoryResponse buildCategoryResponse(Category category, String language) {
        CategoryTranslation catTranslation = categoryTranslationRepository
                .findByCategoryIdAndLanguage(category.getCategoryId(), language)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Category translation not found: categoryId="
                                + category.getCategoryId() + ", language=" + language));

        return new CategoryResponse(
                category.getCategoryId(),
                category.getCode(),
                catTranslation.getName()
        );
    }

    private ContentRelationResponse toRelationResponse(ContentRelation relation) {
        return new ContentRelationResponse(
                relation.getRelationId(),
                relation.getSourceContentId(),
                relation.getTargetContentId(),
                relation.getRelationType()
        );
    }
}
