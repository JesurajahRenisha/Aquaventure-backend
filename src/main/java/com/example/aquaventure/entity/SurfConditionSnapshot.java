package com.example.aquaventure.entity;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "surf_condition_snapshots")
@Getter
@Setter
public class SurfConditionSnapshot extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "surf_location_id", nullable = false)
    private SurfLocation location;

    @Column(nullable = false)
    private LocalDate forecastDate;

    @Column(name = "wave_height_m")
    private Double waveHeightM;
    @Column(name = "wave_period_s")
    private Double wavePeriodS;
    @Column(name = "wind_speed_kmh")
    private Double windSpeedKmh;

    @Column(length = 10)
    private String windDirection;

    @Column(name = "temperature_c")
    private Double temperatureC;
    private Integer weatherCode;

    @Column(length = 100)
    private String weatherSummary;

    /** Nullable free text such as "Rising" or "Low"; Open-Meteo does not provide tides. */
    @Column(length = 30)
    private String tide;

    /** Poor / Fair / Good / Excellent. */
    @Column(length = 20)
    private String rating;

    /** LIVE (fetched from Open-Meteo) or SEED. */
    @Column(nullable = false, length = 20)
    private String source;

    @Column(nullable = false)
    private Instant recordedAt;
}
