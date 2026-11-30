package com.example.aquaventure.service.condition;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.example.aquaventure.config.CacheConfig;
import com.example.aquaventure.exception.ExternalServiceUnavailableException;

@Service
public class OpenMeteoSurfConditionProvider implements SurfConditionProvider {

    private static final String DEFAULT_MARINE_URL = "https://marine-api.open-meteo.com/v1/marine";
    private static final String DEFAULT_WEATHER_URL = "https://api.open-meteo.com/v1/forecast";

    private final RestClient restClient;
    private final String marineUrl;
    private final String weatherUrl;
    private final int forecastDays;

    public OpenMeteoSurfConditionProvider(RestClient restClient) {
        this(restClient, DEFAULT_MARINE_URL, DEFAULT_WEATHER_URL, 7);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public OpenMeteoSurfConditionProvider(RestClient restClient,
                                          @org.springframework.beans.factory.annotation.Value("${app.conditions.marine-url:" + DEFAULT_MARINE_URL + "}") String marineUrl,
                                          @org.springframework.beans.factory.annotation.Value("${app.conditions.forecast-url:" + DEFAULT_WEATHER_URL + "}") String weatherUrl,
                                          @org.springframework.beans.factory.annotation.Value("${app.conditions.forecast-days:7}") int forecastDays) {
        this.restClient = restClient;
        this.marineUrl = marineUrl;
        this.weatherUrl = weatherUrl;
        this.forecastDays = forecastDays;
    }

    @Override
    @Cacheable(value = CacheConfig.SURF_CONDITIONS_CACHE, key = "#latitude + ':' + #longitude")
    public List<DailyCondition> getConditions(double latitude, double longitude) {
        try {
            Map<String, Object> marine = fetch(marineUrl, latitude, longitude,
                    "wave_height,wave_period,wave_direction");
            Map<String, Object> weather = fetch(weatherUrl, latitude, longitude,
                    "temperature_2m,windspeed_10m,winddirection_10m,weather_code");
            return merge(marine, weather);
        } catch (RestClientException | ClassCastException | NullPointerException e) {
            throw new ExternalServiceUnavailableException("Surf conditions are temporarily unavailable", e);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> fetch(String baseUrl, double latitude, double longitude, String hourlyParams) {
        String uri = baseUrl + "?latitude=" + latitude + "&longitude=" + longitude
                + "&hourly=" + hourlyParams + "&timezone=auto&forecast_days=" + forecastDays;
        Map<String, Object> response = restClient.get().uri(uri).retrieve().body(Map.class);
        if (response == null || !(response.get("hourly") instanceof Map)) {
            throw new ExternalServiceUnavailableException("Unexpected response from surf conditions provider");
        }
        return (Map<String, Object>) response.get("hourly");
    }

    @SuppressWarnings("unchecked")
    private List<DailyCondition> merge(Map<String, Object> marineHourly, Map<String, Object> weatherHourly) {
        List<String> times = (List<String>) marineHourly.get("time");
        List<Number> waveHeight = (List<Number>) marineHourly.get("wave_height");
        List<Number> wavePeriod = (List<Number>) marineHourly.get("wave_period");
        List<Number> waveDirection = (List<Number>) marineHourly.get("wave_direction");
        List<Number> temperature = (List<Number>) weatherHourly.get("temperature_2m");
        List<Number> windSpeed = (List<Number>) weatherHourly.get("windspeed_10m");
        List<Number> windDirection = (List<Number>) weatherHourly.get("winddirection_10m");
        List<Number> weatherCode = (List<Number>) weatherHourly.get("weather_code");

        Map<LocalDate, List<Integer>> indexesByDate = new LinkedHashMap<>();
        for (int i = 0; i < times.size(); i++) {
            LocalDate date = LocalDate.parse(times.get(i).substring(0, 10));
            indexesByDate.computeIfAbsent(date, d -> new ArrayList<>()).add(i);
        }

        List<DailyCondition> result = new ArrayList<>();
        for (Map.Entry<LocalDate, List<Integer>> entry : indexesByDate.entrySet()) {
            if (result.size() >= forecastDays) {
                break;
            }
            List<Integer> idx = entry.getValue();
            result.add(new DailyCondition(
                    entry.getKey(),
                    max(waveHeight, idx),
                    avg(wavePeriod, idx),
                    avg(waveDirection, idx),
                    avg(windSpeed, idx),
                    avg(windDirection, idx),
                    avg(temperature, idx),
                    mostSevere(weatherCode, idx)));
        }
        return result;
    }

    /** The most significant WMO weather code during daylight-ish hours (6:00–18:00) of the day. */
    private Integer mostSevere(List<Number> values, List<Integer> indexes) {
        if (values == null) {
            return null;
        }
        Integer worst = null;
        for (int n = 0; n < indexes.size(); n++) {
            int i = indexes.get(n);
            if (i >= values.size() || values.get(i) == null || (indexes.size() == 24 && (n < 6 || n > 18))) {
                continue;
            }
            int code = values.get(i).intValue();
            if (worst == null || code > worst) {
                worst = code;
            }
        }
        return worst;
    }

    private double max(List<Number> values, List<Integer> indexes) {
        double max = Double.NEGATIVE_INFINITY;
        for (int i : indexes) {
            if (values != null && i < values.size() && values.get(i) != null) {
                max = Math.max(max, values.get(i).doubleValue());
            }
        }
        return max == Double.NEGATIVE_INFINITY ? 0 : max;
    }

    private double avg(List<Number> values, List<Integer> indexes) {
        double sum = 0;
        int count = 0;
        for (int i : indexes) {
            if (values != null && i < values.size() && values.get(i) != null) {
                sum += values.get(i).doubleValue();
                count++;
            }
        }
        return count == 0 ? 0 : sum / count;
    }
}
