package com.example.aquaventure.entity;

import jakarta.persistence.*;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Entity
@Table(name = "surf_locations")
public class SurfLocation extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 100)
    private String name;

    @Size(max = 100)
    private String region;

    @Column(length = 2000)
    private String description;

    @NotNull
    private Double latitude;

    @NotNull
    private Double longitude;

    @Column(nullable = false)
    private boolean active = true;

    @lombok.Getter
    @lombok.Setter
    @Column(length = 100)
    private String area;

    @lombok.Getter
    @lombok.Setter
    @Column(length = 100)
    private String bestSeason;

    @lombok.Getter
    @lombok.Setter
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private WaveType waveType;

    @lombok.Getter
    @lombok.Setter
    @Column(length = 500)
    private String imageUrl;

    @lombok.Getter
    @lombok.Setter
    @ElementCollection(fetch = FetchType.EAGER)
    @Enumerated(EnumType.STRING)
    @CollectionTable(name = "surf_location_skill_levels", joinColumns = @JoinColumn(name = "surf_location_id"))
    @Column(name = "skill_level")
    private java.util.Set<SkillLevel> skillLevels = new java.util.HashSet<>();


    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
