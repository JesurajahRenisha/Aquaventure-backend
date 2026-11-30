package com.example.aquaventure.mapper;

import com.example.aquaventure.dto.location.LocationDto;
import com.example.aquaventure.entity.SurfLocation;

public final class SurfLocationMapper {

    private SurfLocationMapper() {
    }

    public static LocationDto toDto(SurfLocation location) {
        LocationDto dto = new LocationDto(
                location.getId(),
                location.getName(),
                location.getRegion(),
                location.getDescription(),
                location.getLatitude(),
                location.getLongitude(),
                location.isActive());
        dto.setArea(location.getArea());
        dto.setBestSeason(location.getBestSeason());
        dto.setWaveType(location.getWaveType());
        dto.setImageUrl(location.getImageUrl());
        dto.setSkillLevels(new java.util.HashSet<>(location.getSkillLevels()));
        dto.setStatus(location.isActive() ? "ACTIVE" : "INACTIVE");
        return dto;
    }
}
