package com.example.aquaventure.service.condition;

import java.time.LocalDate;

/** One day of surf conditions. {@code weatherCode} is the WMO code from Open-Meteo (may be null). */
public record DailyCondition(LocalDate date, double maxWaveHeightM, double avgSwellPeriodSec,
                              double dominantSwellDirectionDeg, double avgWindSpeedKmh,
                              double dominantWindDirectionDeg, double avgTemperatureC, Integer weatherCode) {

    public DailyCondition(LocalDate date, double maxWaveHeightM, double avgSwellPeriodSec,
                          double dominantSwellDirectionDeg, double avgWindSpeedKmh,
                          double dominantWindDirectionDeg, double avgTemperatureC) {
        this(date, maxWaveHeightM, avgSwellPeriodSec, dominantSwellDirectionDeg, avgWindSpeedKmh,
                dominantWindDirectionDeg, avgTemperatureC, null);
    }
}
