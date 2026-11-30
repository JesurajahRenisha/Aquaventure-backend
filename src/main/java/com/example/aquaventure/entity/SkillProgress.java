package com.example.aquaventure.entity;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "skill_progress")
@Getter
@Setter
public class SkillProgress extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "surfer_user_id", nullable = false)
    private User surfer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SkillLevel skillLevel;

    /** 0-100, progress within {@link #skillLevel} toward the next level. */
    @Column(nullable = false)
    private Integer progressPercent;

    @Column(nullable = false)
    private Instant recordedAt;

    @Column(length = 500)
    private String note;
}
