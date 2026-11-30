package com.example.aquaventure.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.ActivityDto;
import com.example.aquaventure.entity.ActivityLog;
import com.example.aquaventure.entity.ActivityType;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.entity.User;
import com.example.aquaventure.repository.ActivityLogRepository;

/** Writes the generic activity feed used by the "Recent Activity" panels on every dashboard. */
@Service
public class ActivityLogService {

    private final ActivityLogRepository activityLogRepository;

    public ActivityLogService(ActivityLogRepository activityLogRepository) {
        this.activityLogRepository = activityLogRepository;
    }

    @Transactional
    public ActivityLog log(ActivityType type, String message, User actor, SurfSchool school, User surfer,
                           String entityType, Long entityId) {
        ActivityLog entry = new ActivityLog();
        entry.setType(type);
        entry.setMessage(message);
        entry.setActor(actor);
        entry.setRole(actor != null ? actor.getRole() : null);
        entry.setSchool(school);
        entry.setSurfer(surfer);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        return activityLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public List<ActivityDto> recentForSchool(Long schoolId) {
        return activityLogRepository.findTop10BySchoolIdOrderByCreatedAtDesc(schoolId).stream().map(ActivityDto::of).toList();
    }

    @Transactional(readOnly = true)
    public List<ActivityDto> recentForSurfer(Long surferId) {
        return activityLogRepository.findTop10BySurferIdOrderByCreatedAtDesc(surferId).stream().map(ActivityDto::of).toList();
    }
}
