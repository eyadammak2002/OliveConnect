package oliveconnectBE.dto;

import java.util.List;
import java.util.UUID;

public final class WeatherDtos {

    private WeatherDtos() {}

    public record Bundle(
            UUID orchardId,
            String orchardName,
            String location,
            Double latitude,
            Double longitude,
            String updatedAt,
            Current current,
            List<Hourly> hourly,
            List<Daily> daily,
            List<Recommendation> recommendations,
            List<Alert> alerts
    ) {}

    public record Current(
            String time,
            double temperature,
            double feelsLike,
            double minTemperature,
            double maxTemperature,
            String condition,
            int weatherCode,
            int humidity,
            double windSpeed,
            int windDirection,
            int precipitationProbability,
            double precipitation,
            double pressure,
            double uvIndex,
            String sunrise,
            String sunset
    ) {}

    public record Hourly(
            String time,
            double temperature,
            int precipitationProbability,
            double precipitation,
            int humidity,
            double windSpeed,
            int weatherCode,
            String condition
    ) {}

    public record Daily(
            String date,
            double minTemperature,
            double maxTemperature,
            int weatherCode,
            String condition,
            double precipitation,
            int precipitationProbability,
            int humidity,
            double windSpeed,
            double uvIndex,
            String sunrise,
            String sunset
    ) {}

    public record Recommendation(
            UUID id,
            String title,
            String description,
            String priority,
            String generatedAt,
            String action
    ) {}

    public record Alert(
            UUID id,
            String type,
            String orchardName,
            String description,
            String severity,
            String generatedAt,
            String prevention
    ) {}

    public record OrchardWeather(
            UUID orchardId,
            String orchardName,
            String location,
            Double latitude,
            Double longitude,
            Current current,
            List<Alert> alerts
    ) {}
}
