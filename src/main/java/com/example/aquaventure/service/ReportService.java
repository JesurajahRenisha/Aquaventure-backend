package com.example.aquaventure.service;

import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.entity.Report;
import com.example.aquaventure.entity.ReportStatus;
import com.example.aquaventure.entity.ReportTargetType;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.repository.ReportRepository;
import com.example.aquaventure.repository.ReviewRepository;
import com.example.aquaventure.repository.SurfSchoolRepository;
import com.example.aquaventure.repository.UserRepository;
import com.example.aquaventure.repository.spec.Specs;

@Service
public class ReportService {

    private final ReportRepository reportRepository;
    private final SurfSchoolRepository surfSchoolRepository;
    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;

    public ReportService(ReportRepository reportRepository, SurfSchoolRepository surfSchoolRepository,
                         ReviewRepository reviewRepository, UserRepository userRepository) {
        this.reportRepository = reportRepository;
        this.surfSchoolRepository = surfSchoolRepository;
        this.reviewRepository = reviewRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public Page<Map<String, Object>> list(ReportStatus status, ReportTargetType targetType, Pageable pageable) {
        Specification<Report> spec = Specs.<Report>eq("status", status).and(Specs.eq("targetType", targetType));
        return reportRepository.findAll(spec, pageable).map(this::toMap);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary() {
        return Summary.of("open", reportRepository.countByStatus(ReportStatus.OPEN),
                "resolved", reportRepository.countByStatus(ReportStatus.RESOLVED),
                "dismissed", reportRepository.countByStatus(ReportStatus.DISMISSED));
    }

    @Transactional
    public Map<String, Object> updateStatus(Long id, ReportStatus status, String note) {
        if (status == ReportStatus.OPEN) {
            throw new ConflictException("INVALID_STATUS", "A report can only be resolved or dismissed");
        }
        Report report = reportRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found: " + id));
        report.setStatus(status);
        report.setResolutionNote(note);
        return toMap(reportRepository.save(report));
    }

    private Map<String, Object> toMap(Report r) {
        return Summary.of("id", r.getId(), "targetType", r.getTargetType(), "targetId", r.getTargetId(),
                "targetName", targetName(r), "reason", r.getReason(), "status", r.getStatus(),
                "resolutionNote", r.getResolutionNote(),
                "reporterName", r.getReporter() != null
                        ? (r.getReporter().getFirstname() + " " + r.getReporter().getLastname()).trim() : "Anonymous",
                "reporterEmail", r.getReporter() != null ? r.getReporter().getEmail() : null,
                "createdAt", r.getCreatedAt());
    }

    private String targetName(Report r) {
        return switch (r.getTargetType()) {
            case SCHOOL -> surfSchoolRepository.findById(r.getTargetId()).map(s -> s.getName()).orElse("Deleted school");
            case USER -> userRepository.findById(r.getTargetId())
                    .map(u -> (u.getFirstname() + " " + u.getLastname()).trim()).orElse("Deleted user");
            case REVIEW -> reviewRepository.findById(r.getTargetId())
                    .map(rv -> "Review of " + rv.getSchool().getName() + " (" + rv.getRating() + "★)")
                    .orElse("Deleted review");
        };
    }
}
