package com.example.aquaventure.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.config.SurfSuitabilityProperties;
import com.example.aquaventure.dto.location.DailyConditionDto;
import com.example.aquaventure.dto.location.SurfConditionDto;
import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.entity.SkillLevel;
import com.example.aquaventure.entity.SurfConditionSnapshot;
import com.example.aquaventure.entity.SurfLocation;
import com.example.aquaventure.repository.SurfConditionSnapshotRepository;
import com.example.aquaventure.repository.spec.Specs;
import com.example.aquaventure.service.condition.DailyCondition;
import com.example.aquaventure.service.condition.SuitabilityCalculator;
import com.example.aquaventure.service.condition.SurfConditionProvider;

@Service
public class SurfConditionService {

    private static final Logger log = LoggerFactory.getLogger(SurfConditionService.class);
    private static final String[] COMPASS = {"N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
            "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"};

    private final SurfLocationService surfLocationService;
    private final SurfConditionProvider surfConditionProvider;
    private final SuitabilityCalculator suitabilityCalculator;
    private SurfConditionSnapshotRepository snapshotRepository;
    private SurfSuitabilityProperties suitabilityProperties;
    private long cacheMinutes = 60;

    public SurfConditionService(SurfLocationService surfLocationService, SurfConditionProvider surfConditionProvider,
                                 SuitabilityCalculator suitabilityCalculator) {
        this.surfLocationService = surfLocationService;
        this.surfConditionProvider = surfConditionProvider;
        this.suitabilityCalculator = suitabilityCalculator;
    }

    @Autowired(required = false)
    public void setSnapshotSupport(SurfConditionSnapshotRepository snapshotRepository,
                                   SurfSuitabilityProperties suitabilityProperties,
                                   @Value("${app.conditions.cache-minutes:60}") long cacheMinutes) {
        this.snapshotRepository = snapshotRepository;
        this.suitabilityProperties = suitabilityProperties;
        this.cacheMinutes = cacheMinutes;
    }

    /** Legacy public endpoint: GET /api/locations/{id}/conditions (live provider, no snapshot fallback). */
    @Transactional(readOnly = true)
    public SurfConditionDto getConditions(Long locationId) {
        SurfLocation location = surfLocationService.getByIdOrThrow(locationId);
        SurfConditionDto dto = new SurfConditionDto();
        dto.setLocationId(location.getId());
        dto.setLocationName(location.getName());
        dto.setDays(surfConditionProvider.getConditions(location.getLatitude(), location.getLongitude())
                .stream().map(this::toDayDto).toList());
        return dto;
    }

    // ------------------------------------------------------------------ snapshot-backed conditions

    public record Forecast(List<SurfConditionSnapshot> days, String source, Instant updatedAt) {
        public SurfConditionSnapshot today() {
            return days.isEmpty() ? null : days.get(0);
        }
    }

    /**
     * Conditions from today onward. Uses a recent LIVE snapshot when there is one; otherwise calls Open-Meteo
     * (when {@code preferLive}, or when nothing is stored for today) and stores the result. If the call fails,
     * falls back to the latest stored snapshots and reports {@code source = "cached"}.
     */
    @Transactional
    public Forecast forecast(SurfLocation location, boolean preferLive) {
        LocalDate today = LocalDate.now(Specs.ZONE);
        List<SurfConditionSnapshot> stored = snapshotRepository
                .findByLocationIdAndForecastDateGreaterThanEqualOrderByForecastDateAsc(location.getId(), today);
        SurfConditionSnapshot first = stored.isEmpty() ? null : stored.get(0);
        boolean freshLive = first != null && first.getForecastDate().equals(today) && "LIVE".equals(first.getSource())
                && first.getRecordedAt().isAfter(Instant.now().minus(Duration.ofMinutes(cacheMinutes)));
        if (freshLive) {
            return new Forecast(stored, "live", first.getRecordedAt());
        }
        boolean hasToday = first != null && first.getForecastDate().equals(today);
        if (preferLive || !hasToday) {
            try {
                List<DailyCondition> live = surfConditionProvider.getConditions(location.getLatitude(), location.getLongitude());
                List<SurfConditionSnapshot> saved = new ArrayList<>();
                Instant now = Instant.now();
                for (DailyCondition day : live) {
                    if (day.date().isBefore(today)) {
                        continue;
                    }
                    SurfConditionSnapshot snap = snapshotRepository
                            .findByLocationIdAndForecastDate(location.getId(), day.date())
                            .orElseGet(SurfConditionSnapshot::new);
                    snap.setLocation(location);
                    snap.setForecastDate(day.date());
                    snap.setWaveHeightM(round1(day.maxWaveHeightM()));
                    snap.setWavePeriodS(round1(day.avgSwellPeriodSec()));
                    snap.setWindSpeedKmh(round1(day.avgWindSpeedKmh()));
                    snap.setWindDirection(compass(day.dominantWindDirectionDeg()));
                    snap.setTemperatureC(round1(day.avgTemperatureC()));
                    snap.setWeatherCode(day.weatherCode());
                    snap.setWeatherSummary(weatherSummary(day.weatherCode()));
                    snap.setRating(rating(day.maxWaveHeightM(), day.avgSwellPeriodSec(), day.avgWindSpeedKmh()));
                    snap.setSource("LIVE");
                    snap.setRecordedAt(now);
                    saved.add(snapshotRepository.save(snap));
                }
                if (!saved.isEmpty()) {
                    return new Forecast(saved, "live", now);
                }
            } catch (RuntimeException e) {
                log.warn("Live surf conditions unavailable for {}: {}", location.getName(), e.getMessage());
            }
        }
        if (!stored.isEmpty()) {
            return new Forecast(stored, "cached", first.getRecordedAt());
        }
        return snapshotRepository.findFirstByLocationIdAndForecastDateLessThanEqualOrderByForecastDateDesc(location.getId(), today)
                .map(s -> new Forecast(List.of(s), "cached", s.getRecordedAt()))
                .orElse(new Forecast(List.of(), "unavailable", null));
    }

    /** GET /api/surfer/me/conditions: current conditions, forecast and tips for the surfer's level. */
    @Transactional
    public Map<String, Object> conditionsFor(SurfLocation location, SkillLevel level) {
        Forecast f = forecast(location, true);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("location", Summary.of("id", location.getId(), "name", location.getName(), "region",
                location.getRegion(), "area", location.getArea(), "waveType", location.getWaveType(),
                "bestSeason", location.getBestSeason(), "imageUrl", location.getImageUrl(),
                "latitude", location.getLatitude(), "longitude", location.getLongitude()));
        result.put("source", f.source());
        result.put("updatedAt", f.updatedAt());
        result.put("current", f.today() == null ? null : toMap(f.today()));
        result.put("forecast", f.days().stream().limit(7).map(SurfConditionService::toMap).toList());
        result.put("tips", tips(f.today(), level));
        result.put("suitableFor", f.today() == null ? List.of() : suitableLevels(f.today()));
        return result;
    }

    public static Map<String, Object> toMap(SurfConditionSnapshot s) {
        return Summary.of("date", s.getForecastDate(), "waveHeightM", s.getWaveHeightM(), "wavePeriodS", s.getWavePeriodS(),
                "windSpeedKmh", s.getWindSpeedKmh(), "windDirection", s.getWindDirection(),
                "temperatureC", s.getTemperatureC(), "weatherCode", s.getWeatherCode(),
                "weatherSummary", s.getWeatherSummary(), "tide", s.getTide(), "rating", s.getRating());
    }

    private List<String> suitableLevels(SurfConditionSnapshot s) {
        List<String> levels = new ArrayList<>();
        if (suitabilityProperties == null || s.getWaveHeightM() == null || s.getWindSpeedKmh() == null) {
            return levels;
        }
        for (SkillLevel level : List.of(SkillLevel.BEGINNER, SkillLevel.INTERMEDIATE, SkillLevel.ADVANCED)) {
            var t = suitabilityProperties.forLevel(level);
            if (s.getWaveHeightM() <= t.getMaxWaveHeightM() && s.getWindSpeedKmh() <= t.getMaxWindSpeedKmh()) {
                levels.add(level.name());
            }
        }
        return levels;
    }

    /** Plain-language surfing tips for the day's conditions and the surfer's level. */
    public List<String> tips(SurfConditionSnapshot s, SkillLevel level) {
        List<String> tips = new ArrayList<>();
        SkillLevel lvl = level == null ? SkillLevel.BEGINNER : level;
        if (s != null && s.getWaveHeightM() != null) {
            double wave = s.getWaveHeightM();
            if (lvl == SkillLevel.BEGINNER && wave > 1.2) {
                tips.add("Waves are above 1.2 m – stay in the white water on the inside or surf with an instructor today.");
            } else if (lvl == SkillLevel.BEGINNER) {
                tips.add("Friendly size for learning – practise your pop-up on the sand, then catch white-water waves.");
            } else if (lvl == SkillLevel.INTERMEDIATE && wave > 2.0) {
                tips.add("Solid swell – pick a sheltered spot or the point's inside section and watch a few sets first.");
            } else if (lvl == SkillLevel.ADVANCED && wave >= 1.5) {
                tips.add("Good size for performance surfing – the outside peaks should be working.");
            } else {
                tips.add("Fun waves for your level – a good day to work on turns and wave selection.");
            }
            if (s.getWavePeriodS() != null && s.getWavePeriodS() >= 12) {
                tips.add("Long-period swell (" + s.getWavePeriodS() + " s): expect powerful, well-spaced sets – wait for the lull to paddle out.");
            }
        }
        if (s != null && s.getWindSpeedKmh() != null && s.getWindSpeedKmh() > 18) {
            tips.add("Wind is up (" + Math.round(s.getWindSpeedKmh()) + " km/h) – surf early morning before it gets choppy.");
        } else {
            tips.add("Best time to surf is early morning (6–9 AM) when the wind is lightest.");
        }
        if (s != null && s.getTemperatureC() != null && s.getTemperatureC() >= 29) {
            tips.add("It's hot (" + Math.round(s.getTemperatureC()) + " °C) – wear a rash guard, reef-safe sunscreen and drink plenty of water.");
        }
        if (s != null && s.getTide() != null) {
            tips.add("Tide is " + s.getTide().toLowerCase() + " – reef and point breaks are usually safer around mid to high tide.");
        }
        tips.add("Always check the rip currents and ask local surfers or lifeguards before paddling out.");
        return tips;
    }

    // ------------------------------------------------------------------ helpers

    public static String rating(double waveHeight, double period, double wind) {
        double score = 0;
        score += waveHeight < 0.3 ? 0 : waveHeight < 0.6 ? 0.5 : waveHeight < 1.0 ? 1.25 : waveHeight <= 2.0 ? 2 : waveHeight <= 3.0 ? 1.5 : 1;
        score += period >= 12 ? 2 : period >= 9 ? 1.5 : period >= 7 ? 1 : 0.5;
        score += wind <= 10 ? 2 : wind <= 18 ? 1.5 : wind <= 25 ? 1 : 0;
        return score >= 5 ? "Excellent" : score >= 3.8 ? "Good" : score >= 2.5 ? "Fair" : "Poor";
    }

    public static String weatherSummary(Integer code) {
        if (code == null) {
            return "Partly cloudy";
        }
        if (code == 0) {
            return "Sunny";
        }
        if (code <= 2) {
            return "Partly cloudy";
        }
        if (code == 3) {
            return "Cloudy";
        }
        if (code == 45 || code == 48) {
            return "Fog";
        }
        if (code >= 51 && code <= 57) {
            return "Drizzle";
        }
        if ((code >= 61 && code <= 67) || (code >= 80 && code <= 82)) {
            return "Rain showers";
        }
        if (code >= 95) {
            return "Thunderstorms";
        }
        return "Cloudy";
    }

    public static String compass(double degrees) {
        int index = (int) Math.round(((degrees % 360) + 360) % 360 / 22.5) % 16;
        return COMPASS[index];
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private DailyConditionDto toDayDto(DailyCondition condition) {
        DailyConditionDto dto = new DailyConditionDto();
        dto.setDate(condition.date());
        dto.setMaxWaveHeightM(condition.maxWaveHeightM());
        dto.setAvgSwellPeriodSec(condition.avgSwellPeriodSec());
        dto.setDominantSwellDirectionDeg(condition.dominantSwellDirectionDeg());
        dto.setAvgWindSpeedKmh(condition.avgWindSpeedKmh());
        dto.setDominantWindDirectionDeg(condition.dominantWindDirectionDeg());
        dto.setAvgTemperatureC(condition.avgTemperatureC());
        dto.setSuitability(suitabilityCalculator.calculate(condition));
        return dto;
    }
}
