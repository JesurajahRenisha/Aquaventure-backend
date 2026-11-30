package com.example.aquaventure.service;

import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.dto.school.EquipmentDto;
import com.example.aquaventure.dto.school.UpsertEquipmentRequest;
import com.example.aquaventure.entity.ActivityType;
import com.example.aquaventure.entity.Equipment;
import com.example.aquaventure.entity.EquipmentStatus;
import com.example.aquaventure.entity.EquipmentType;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.exception.OwnershipViolationException;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.mapper.EquipmentMapper;
import com.example.aquaventure.repository.BookingEquipmentItemRepository;
import com.example.aquaventure.repository.EquipmentRepository;
import com.example.aquaventure.repository.spec.Specs;

@Service
public class EquipmentService {

    private final EquipmentRepository equipmentRepository;
    private final SurfSchoolService surfSchoolService;
    private final BookingEquipmentItemRepository bookingEquipmentItemRepository;
    private final ActivityLogService activityLogService;

    public EquipmentService(EquipmentRepository equipmentRepository, SurfSchoolService surfSchoolService,
                             BookingEquipmentItemRepository bookingEquipmentItemRepository,
                             ActivityLogService activityLogService) {
        this.equipmentRepository = equipmentRepository;
        this.surfSchoolService = surfSchoolService;
        this.bookingEquipmentItemRepository = bookingEquipmentItemRepository;
        this.activityLogService = activityLogService;
    }

    @Transactional(readOnly = true)
    public Page<EquipmentDto> list(Long ownerId, Pageable pageable) {
        return list(ownerId, null, null, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<EquipmentDto> list(Long ownerId, EquipmentType type, EquipmentStatus status, String q, Pageable pageable) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Specification<Equipment> spec = Specs.<Equipment>eq("school.id", school.getId())
                .and(Specs.eq("type", type))
                .and(Specs.eq("status", status))
                .and(Specs.search(q, "name"));
        return equipmentRepository.findAll(spec, pageable).map(EquipmentMapper::toDto);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary(Long ownerId) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Specification<Equipment> base = Specs.eq("school.id", school.getId());
        long totalUnits = equipmentRepository.findAll(base).stream().mapToLong(e -> e.getTotalQuantity()).sum();
        return Summary.of("totalEquipment", equipmentRepository.count(base), "totalUnits", totalUnits,
                "available", equipmentRepository.count(base.and(Specs.eq("status", EquipmentStatus.AVAILABLE))),
                "inUse", equipmentRepository.count(base.and(Specs.eq("status", EquipmentStatus.IN_USE))),
                "maintenance", equipmentRepository.count(base.and(Specs.eq("status", EquipmentStatus.MAINTENANCE))));
    }

    @Transactional(readOnly = true)
    public EquipmentDto get(Long ownerId, Long equipmentId) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        return EquipmentMapper.toDto(getOwnedOrThrow(equipmentId, school.getId()));
    }

    @Transactional
    public EquipmentDto create(Long ownerId, UpsertEquipmentRequest request) {
        SurfSchool school = surfSchoolService.getOwnedApprovedSchoolOrThrow(ownerId);
        Equipment equipment = new Equipment();
        equipment.setSchool(school);
        apply(equipment, request);
        equipment = equipmentRepository.save(equipment);
        activityLogService.log(ActivityType.EQUIPMENT_UPDATED, "Equipment \"" + equipment.getName() + "\" added",
                school.getOwner(), school, null, "EQUIPMENT", equipment.getId());
        return EquipmentMapper.toDto(equipment);
    }

    @Transactional
    public EquipmentDto update(Long ownerId, Long equipmentId, UpsertEquipmentRequest request) {
        SurfSchool school = surfSchoolService.getOwnedApprovedSchoolOrThrow(ownerId);
        Equipment equipment = getOwnedOrThrow(equipmentId, school.getId());
        apply(equipment, request);
        return EquipmentMapper.toDto(equipmentRepository.save(equipment));
    }

    @Transactional
    public void delete(Long ownerId, Long equipmentId) {
        SurfSchool school = surfSchoolService.getOwnedApprovedSchoolOrThrow(ownerId);
        Equipment equipment = getOwnedOrThrow(equipmentId, school.getId());
        if (bookingEquipmentItemRepository.existsByEquipmentId(equipment.getId())) {
            throw new ConflictException("EQUIPMENT_IN_BOOKINGS",
                    "This equipment is referenced by bookings. Set it to Maintenance instead of deleting it.");
        }
        equipmentRepository.delete(equipment);
    }

    private Equipment getOwnedOrThrow(Long equipmentId, Long schoolId) {
        Equipment equipment = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Equipment not found: " + equipmentId));
        if (!equipment.getSchool().getId().equals(schoolId)) {
            throw new OwnershipViolationException("This equipment does not belong to your school");
        }
        return equipment;
    }

    private void apply(Equipment equipment, UpsertEquipmentRequest request) {
        equipment.setType(request.getType());
        equipment.setName(request.getName());
        equipment.setSize(request.getSize());
        equipment.setTotalQuantity(request.getTotalQuantity());
        int available = request.getAvailableQuantity() != null ? request.getAvailableQuantity() : request.getTotalQuantity();
        if (available > request.getTotalQuantity()) {
            throw new ConflictException("INVALID_QUANTITY", "Available quantity cannot exceed the total quantity");
        }
        equipment.setAvailableQuantity(available);
        equipment.setRentalPricePerHour(request.getRentalPricePerHour());
        equipment.setRentalPricePerDay(request.getRentalPricePerDay());
        equipment.setCondition(request.getCondition());
        equipment.setDescription(request.getDescription());
        equipment.setImageUrl(request.getImageUrl());
        if (request.getStatus() != null) {
            equipment.setStatus(request.getStatus());
        } else {
            equipment.setAvailable(request.isAvailable());
        }
    }
}
