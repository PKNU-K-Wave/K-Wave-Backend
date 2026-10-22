package com.init.kwave.content.service;

import com.init.kwave.common.util.SupportedLanguage;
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
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ContentService {

    // 번역이 없어 도메인 원래 제목(곡·아티스트명 등)을 그대로 보여 줬다는 표시
    public static final String ORIGINAL_LANGUAGE = "original";

    private final ContentRepository contentRepository;
    private final ContentTranslationRepository contentTranslationRepository;
    private final ContentRelationRepository contentRelationRepository;
    private final CategoryTranslationRepository categoryTranslationRepository;
    private final SubcategoryTranslationRepository subcategoryTranslationRepository;

    // 콘텐츠 단건을 조회한다. 요청 언어 번역이 없으면 한국어, 그것도 없으면 원래 제목으로 대신한다
    public ContentResponse getContent(Integer contentId, String language) {
        log.debug("콘텐츠 조회 요청: contentId={}, language={}", contentId, language);

        Content content = contentRepository.findById(contentId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Content not found: " + contentId));

        Optional<ContentTranslation> translation = findContentTranslation(contentId, language);
        Optional<String> originalTitle = translation.isPresent()
                ? Optional.empty() : contentRepository.findOriginalTitle(contentId);
        String title = translation.map(ContentTranslation::getTitle).or(() -> originalTitle).orElse(null);
        String resolvedLanguage = translation.map(ContentTranslation::getLanguage)
                .orElse(originalTitle.isPresent() ? ORIGINAL_LANGUAGE : null);

        List<ContentRelationResponse> relations = contentRelationRepository
                .findAllByContentId(contentId)
                .stream()
                .map(this::toRelationResponse)
                .toList();

        return new ContentResponse(
                content.getContentId(),
                title,
                translation.map(ContentTranslation::getDescription).orElse(null),
                resolvedLanguage,
                buildSubcategoryResponse(content.getSubcategory(), language),
                relations
        );
    }

    // 요청 언어 번역을 찾고, 없으면 한국어 번역을 찾는다
    private Optional<ContentTranslation> findContentTranslation(Integer contentId, String language) {
        return contentTranslationRepository.findByContentIdAndLanguage(contentId, language)
                .or(() -> contentTranslationRepository.findByContentIdAndLanguage(contentId, SupportedLanguage.KOREAN));
    }

    private SubcategoryResponse buildSubcategoryResponse(Subcategory subcategory, String language) {
        String name = subcategoryTranslationRepository
                .findBySubcategoryIdAndLanguage(subcategory.getSubcategoryId(), language)
                .or(() -> subcategoryTranslationRepository
                        .findBySubcategoryIdAndLanguage(subcategory.getSubcategoryId(), SupportedLanguage.KOREAN))
                .map(SubcategoryTranslation::getName)
                .orElse(subcategory.getCode());

        return new SubcategoryResponse(
                subcategory.getSubcategoryId(),
                subcategory.getCode(),
                name,
                buildCategoryResponse(subcategory.getCategory(), language)
        );
    }

    private CategoryResponse buildCategoryResponse(Category category, String language) {
        String name = categoryTranslationRepository
                .findByCategoryIdAndLanguage(category.getCategoryId(), language)
                .or(() -> categoryTranslationRepository
                        .findByCategoryIdAndLanguage(category.getCategoryId(), SupportedLanguage.KOREAN))
                .map(CategoryTranslation::getName)
                .orElse(category.getCode());

        return new CategoryResponse(
                category.getCategoryId(),
                category.getCode(),
                name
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
