package com.example.aquaventure.service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.location.LocationDto;
import com.example.aquaventure.dto.location.UpsertLocationRequest;
import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.entity.SchoolStatus;
import com.example.aquaventure.entity.SurfLocation;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.exception.DuplicateResourceException;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.mapper.SurfLocationMapper;
import com.example.aquaventure.repository.SurfLocationRepository;
import com.example.aquaventure.repository.SurfSchoolRepository;
import com.example.aquaventure.repository.spec.Specs;

@Service
public class SurfLocationService {

    private final SurfLocationRepository surfLocationRepository;
    private SurfSchoolRepository surfSchoolRepository;

    public SurfLocationService(SurfLocationRepository surfLocationRepository) {
        this.surfLocationRepository = surfLocationRepository;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSurfSchoolRepository(SurfSchoolRepository surfSchoolRepository) {
        this.surfSchoolRepository = surfSchoolRepository;
    }

    @Transactional(readOnly = true)
    public List<LocationDto> listActive() {
        return surfLocationRepository.findByActiveTrue().stream().map(SurfLocationMapper::toDto)
                .sorted(java.util.Comparator.comparing(LocationDto::getName)).toList();
    }

    @Transactional(readOnly = true)
    public List<LocationDto> listAll() {
        return surfLocationRepository.findAll().stream().map(SurfLocationMapper::toDto).toList();
    }

    /** @param status ALL / ACTIVE / INACTIVE */
    @Transactional(readOnly = true)
    public Page<LocationDto> search(String status, String region, String q, Pageable pageable) {
        Specification<SurfLocation> spec = Specs.<SurfLocation>search(q, "name", "area", "region");
        if ("ACTIVE".equalsIgnoreCase(status)) {
            spec = spec.and(Specs.eq("active", true));
        } else if ("INACTIVE".equalsIgnoreCase(status)) {
            spec = spec.and(Specs.eq("active", false));
        }
        if (region != null && !region.isBlank()) {
            spec = spec.and((root, query, cb) -> cb.equal(cb.lower(root.get("region")), region.toLowerCase()));
        }
        return surfLocationRepository.findAll(spec, pageable).map(this::withSchoolCount);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary() {
        long active = surfLocationRepository.countByActive(true);
        long inactive = surfLocationRepository.countByActive(false);
        List<String> regions = surfLocationRepository.findAll().stream().map(SurfLocation::getRegion)
                .filter(r -> r != null && !r.isBlank()).distinct().sorted().toList();
        return Summary.of("total", active + inactive, "active", active, "inactive", inactive, "regions", regions);
    }

    public SurfLocation getByIdOrThrow(Long id) {
        return surfLocationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Location not found: " + id));
    }

    @Transactional(readOnly = true)
    public LocationDto getDto(Long id) {
        return withSchoolCount(getByIdOrThrow(id));
    }

    @Transactional
    public LocationDto create(UpsertLocationRequest request) {
        surfLocationRepository.findByNameIgnoreCase(request.getName().trim()).ifPresent(l -> {
            throw new DuplicateResourceException("A surf location named \"" + l.getName() + "\" already exists");
        });
        SurfLocation location = new SurfLocation();
        apply(location, request);
        return SurfLocationMapper.toDto(surfLocationRepository.save(location));
    }

    @Transactional
    public LocationDto update(Long id, UpsertLocationRequest request) {
        SurfLocation location = getByIdOrThrow(id);
        surfLocationRepository.findByNameIgnoreCase(request.getName().trim())
                .filter(other -> !other.getId().equals(id))
                .ifPresent(l -> {
                    throw new DuplicateResourceException("A surf location named \"" + l.getName() + "\" already exists");
                });
        apply(location, request);
        return SurfLocationMapper.toDto(surfLocationRepository.save(location));
    }

    /** Hides the location from surfers (listings, recommendations, explorer) without deleting its record. */
    @Transactional
    public LocationDto setActive(Long id, boolean active) {
        SurfLocation location = getByIdOrThrow(id);
        location.setActive(active);
        return SurfLocationMapper.toDto(surfLocationRepository.save(location));
    }

    public void softDelete(Long id) {
        setActive(id, false);
    }

    /** Approved, non-deleted schools that operate at the location. */
    @Transactional(readOnly = true)
    public List<SurfSchool> schoolsAt(Long locationId) {
        if (surfSchoolRepository == null) {
            return List.of();
        }
        Specification<SurfSchool> spec = Specs.<SurfSchool>eq("status", SchoolStatus.APPROVED)
                .and(Specs.isNull("deletedAt"))
                .and((root, query, cb) -> {
                    query.distinct(true);
                    return cb.equal(root.join("locations").get("id"), locationId);
                });
        return surfSchoolRepository.findAll(spec);
    }

    private LocationDto withSchoolCount(SurfLocation location) {
        LocationDto dto = SurfLocationMapper.toDto(location);
        dto.setSchoolCount((long) schoolsAt(location.getId()).size());
        return dto;
    }

    private void apply(SurfLocation location, UpsertLocationRequest request) {
        location.setName(request.getName().trim());
        location.setRegion(request.getRegion());
        location.setDescription(request.getDescription());
        location.setLatitude(request.getLatitude());
        location.setLongitude(request.getLongitude());
        location.setActive(request.isActive());
        location.setArea(request.getArea());
        location.setBestSeason(request.getBestSeason());
        location.setWaveType(request.getWaveType());
        if (request.getImageUrl() != null) {
            location.setImageUrl(request.getImageUrl());
        }
        if (request.getSkillLevels() != null) {
            location.setSkillLevels(new HashSet<>(request.getSkillLevels()));
        }
    }
}
