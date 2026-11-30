package com.example.aquaventure.dto.school;

import java.util.List;

import com.example.aquaventure.entity.SchoolStatus;

public class SchoolProfileDto {

    private Long id;
    private String name;
    private String description;
    private String address;
    private String contactPhone;
    private String contactEmail;
    private String logoUrl;
    private List<String> imageUrls;
    private SchoolStatus status;
    private String rejectionReason;
    private List<Long> locationIds;
    private List<String> locationNames;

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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public void setContactPhone(String contactPhone) {
        this.contactPhone = contactPhone;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public void setContactEmail(String contactEmail) {
        this.contactEmail = contactEmail;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public void setLogoUrl(String logoUrl) {
        this.logoUrl = logoUrl;
    }

    public List<String> getImageUrls() {
        return imageUrls;
    }

    public void setImageUrls(List<String> imageUrls) {
        this.imageUrls = imageUrls;
    }

    public SchoolStatus getStatus() {
        return status;
    }

    public void setStatus(SchoolStatus status) {
        this.status = status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public void setRejectionReason(String rejectionReason) {
        this.rejectionReason = rejectionReason;
    }

    public List<Long> getLocationIds() {
        return locationIds;
    }

    public void setLocationIds(List<Long> locationIds) {
        this.locationIds = locationIds;
    }

    public List<String> getLocationNames() {
        return locationNames;
    }

    public void setLocationNames(List<String> locationNames) {
        this.locationNames = locationNames;
    }

    @lombok.Getter
    @lombok.Setter
    private String contactPersonName;

    @lombok.Getter
    @lombok.Setter
    private String instagramUrl;

    @lombok.Getter
    @lombok.Setter
    private String facebookUrl;

    @lombok.Getter
    @lombok.Setter
    private String websiteUrl;

    @lombok.Getter
    @lombok.Setter
    private java.time.LocalTime openingTime;

    @lombok.Getter
    @lombok.Setter
    private java.time.LocalTime closingTime;

    @lombok.Getter
    @lombok.Setter
    private com.example.aquaventure.entity.SchoolCategory category;

    @lombok.Getter
    @lombok.Setter
    private String region;

    @lombok.Getter
    @lombok.Setter
    private String coverImageUrl;

    @lombok.Getter
    @lombok.Setter
    private String businessRegistrationNumber;

    @lombok.Getter
    @lombok.Setter
    private java.time.Instant createdAt;

    @lombok.Getter
    @lombok.Setter
    private java.util.Map<String, Object> stats;

}
