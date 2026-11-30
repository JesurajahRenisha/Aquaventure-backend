package com.example.aquaventure.dto.portal;

import java.time.Instant;

import com.example.aquaventure.entity.ActivityLog;
import com.example.aquaventure.entity.ActivityType;

public record ActivityDto(Long id, ActivityType type, String message, String entityType, Long entityId, Instant createdAt) {

    public static ActivityDto of(ActivityLog log) {
        return new ActivityDto(log.getId(), log.getType(), log.getMessage(), log.getEntityType(), log.getEntityId(),
                log.getCreatedAt());
    }
}
