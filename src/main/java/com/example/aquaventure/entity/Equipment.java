package com.example.aquaventure.entity;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

@Entity
@Table(name = "equipment")
public class Equipment extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "school_id", nullable = false)
    private SurfSchool school;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EquipmentType type;

    @NotBlank
    @Size(max = 150)
    private String name;

    @Size(max = 50)
    private String size;

    @NotNull
    @PositiveOrZero
    private Integer totalQuantity;

    @PositiveOrZero
    private BigDecimal rentalPricePerHour;

    @PositiveOrZero
    private BigDecimal rentalPricePerDay;

    @Column(nullable = false)
    private boolean available = true;

    @lombok.Getter
    @lombok.Setter
    @Column(nullable = false)
    private Integer availableQuantity = 0;

    @lombok.Getter
    @lombok.Setter
    @Column(name = "condition", length = 50)
    private String condition;

    @lombok.Getter
    @lombok.Setter
    @Column(length = 2000)
    private String description;

    @lombok.Getter
    @lombok.Setter
    @Column(length = 500)
    private String imageUrl;

    @lombok.Getter
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EquipmentStatus status = EquipmentStatus.AVAILABLE;

    /** Keeps the legacy {@code available} flag in sync with the status. */
    public void setStatus(EquipmentStatus status) {
        this.status = status;
        this.available = status != EquipmentStatus.MAINTENANCE;
    }


    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public SurfSchool getSchool() {
        return school;
    }

    public void setSchool(SurfSchool school) {
        this.school = school;
    }

    public EquipmentType getType() {
        return type;
    }

    public void setType(EquipmentType type) {
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSize() {
        return size;
    }

    public void setSize(String size) {
        this.size = size;
    }

    public Integer getTotalQuantity() {
        return totalQuantity;
    }

    public void setTotalQuantity(Integer totalQuantity) {
        this.totalQuantity = totalQuantity;
    }

    public BigDecimal getRentalPricePerHour() {
        return rentalPricePerHour;
    }

    public void setRentalPricePerHour(BigDecimal rentalPricePerHour) {
        this.rentalPricePerHour = rentalPricePerHour;
    }

    public BigDecimal getRentalPricePerDay() {
        return rentalPricePerDay;
    }

    public void setRentalPricePerDay(BigDecimal rentalPricePerDay) {
        this.rentalPricePerDay = rentalPricePerDay;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
        if (!available) {
            this.status = EquipmentStatus.MAINTENANCE;
        } else if (this.status == EquipmentStatus.MAINTENANCE) {
            this.status = EquipmentStatus.AVAILABLE;
        }
    }
}
