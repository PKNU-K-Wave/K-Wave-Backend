package com.init.kwave.content.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(
        name = "content_relations",
        uniqueConstraints = @UniqueConstraint(
                name = "UQ_content_relations",
                columnNames = {"source_content_id", "target_content_id", "relation_type"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContentRelation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "relation_id")
    private Integer relationId;

    @Column(name = "source_content_id", nullable = false)
    private Integer sourceContentId;

    @Column(name = "target_content_id", nullable = false)
    private Integer targetContentId;

    @Column(name = "relation_type", nullable = false, length = 50)
    private String relationType;

    @Builder
    private ContentRelation(Integer sourceContentId, Integer targetContentId, String relationType) {
        this.sourceContentId = sourceContentId;
        this.targetContentId = targetContentId;
        this.relationType = relationType;
    }
}
