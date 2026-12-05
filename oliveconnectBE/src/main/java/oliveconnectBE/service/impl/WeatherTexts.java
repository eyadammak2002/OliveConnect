package oliveconnectBE.service.impl;

import oliveconnectBE.config.Lang;
import oliveconnectBE.dto.WeatherDtos.Alert;
import oliveconnectBE.dto.WeatherDtos.Bundle;
import oliveconnectBE.dto.WeatherDtos.Current;
import oliveconnectBE.dto.WeatherDtos.Daily;
import oliveconnectBE.dto.WeatherDtos.Hourly;
import oliveconnectBE.dto.WeatherDtos.Recommendation;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Textes météo calculés par le serveur. Ils sont produits et enregistrés en français (forme de référence, identique
 * quelle que soit la langue du demandeur ou la tâche planifiée), puis traduits à la lecture selon {@code Accept-Language}.
 * Aucune donnée enregistrée n'est modifiée ; un texte non reconnu est renvoyé tel quel.
 */
final class WeatherTexts {

    private WeatherTexts() {}

    /** Libellé français du code météo WMO (Open-Meteo). */
    static String conditionFr(int code) {
        if (code == 0) return "Ensoleillé";
        if (code == 1) return "Majoritairement ensoleillé";
        if (code == 2) return "Partiellement nuageux";
        if (code == 3) return "Couvert";
        if (code == 45 || code == 48) return "Brouillard";
        if (code >= 51 && code <= 57) return "Bruine";
        if (code >= 61 && code <= 67) return "Pluie";
        if (code >= 71 && code <= 77) return "Neige";
        if (code >= 80 && code <= 82) return "Averses";
        if (code >= 85 && code <= 86) return "Averses de neige";
        if (code >= 95) return "Orage";
        return "Conditions variables";
    }

    static String conditionEn(int code) {
        if (code == 0) return "Sunny";
        if (code == 1) return "Mostly sunny";
        if (code == 2) return "Partly cloudy";
        if (code == 3) return "Overcast";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if (code >= 61 && code <= 67) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Showers";
        if (code >= 85 && code <= 86) return "Snow showers";
        if (code >= 95) return "Thunderstorm";
        return "Variable conditions";
    }

    /** Alertes par type : description et prévention en anglais. */
    private static final Map<String, String[]> ALERTS_EN = Map.of(
            "PLUIE_IMPORTANTE", new String[] {"Heavy rainfall is expected in the coming days.",
                    "Protect harvest equipment and check access to the orchard."},
            "VENT_FORT", new String[] {"Sustained gusts are expected; working conditions may be degraded.",
                    "Avoid exposed work during periods of strong wind."},
            "CHALEUR", new String[] {"A maximum temperature of at least 38 °C is expected.",
                    "Favour cooler hours, stay hydrated and keep an eye on workers."},
            "GEL", new String[] {"Near-freezing or sub-zero temperatures are expected.",
                    "Monitor local forecasts and inspect the trees after the episode."},
            "HUMIDITE_ELEVEE", new String[] {"Air humidity is very high; olive drying may be slowed down.",
                    "Ensure good ventilation and avoid storing wet fruit in piles."},
            "VIGILANCE_SECHERESSE", new String[] {"No significant rain appears in the 7-day forecast; this is not a drought diagnosis.",
                    "Check soil moisture and water needs with a local agricultural advisor."});

    static final String FAVORABLE_PREFIX = "Fenêtre météo favorable · ";
    static final String MONITOR_TITLE = "Surveiller les conditions de récolte";
    static final String INSPECTION_TITLE = "Inspection après les pluies";
    private static final Pattern FAVORABLE_COUNT = Pattern.compile("· (\\d+) jour");
    private static final Pattern FAVORABLE_DATES = Pattern.compile("notamment le (.+?)\\. Cette indication");

    static Bundle localize(Bundle bundle) {
        if (bundle == null || !Lang.en()) return bundle;
        Current c = bundle.current();
        Current current = c == null ? null : new Current(c.time(), c.temperature(), c.feelsLike(), c.minTemperature(),
                c.maxTemperature(), conditionEn(c.weatherCode()), c.weatherCode(), c.humidity(), c.windSpeed(),
                c.windDirection(), c.precipitationProbability(), c.precipitation(), c.pressure(), c.uvIndex(),
                c.sunrise(), c.sunset());
        List<Hourly> hourly = bundle.hourly() == null ? null : bundle.hourly().stream()
                .map(h -> new Hourly(h.time(), h.temperature(), h.precipitationProbability(), h.precipitation(),
                        h.humidity(), h.windSpeed(), h.weatherCode(), conditionEn(h.weatherCode())))
                .toList();
        return new Bundle(bundle.orchardId(), bundle.orchardName(), bundle.location(), bundle.latitude(),
                bundle.longitude(), bundle.updatedAt(), current, hourly, localizeDaily(bundle.daily()),
                localizeRecommendations(bundle.recommendations()), localizeAlerts(bundle.alerts()));
    }

    static List<Daily> localizeDaily(List<Daily> daily) {
        if (daily == null || !Lang.en()) return daily;
        return daily.stream()
                .map(d -> new Daily(d.date(), d.minTemperature(), d.maxTemperature(), d.weatherCode(),
                        conditionEn(d.weatherCode()), d.precipitation(), d.precipitationProbability(), d.humidity(),
                        d.windSpeed(), d.uvIndex(), d.sunrise(), d.sunset()))
                .toList();
    }

    static List<Alert> localizeAlerts(List<Alert> alerts) {
        if (alerts == null || !Lang.en()) return alerts;
        return alerts.stream().map(WeatherTexts::localize).toList();
    }

    static Alert localize(Alert alert) {
        if (alert == null || !Lang.en()) return alert;
        String[] texts = ALERTS_EN.get(alert.type());
        if (texts == null) return alert;
        return new Alert(alert.id(), alert.type(), alert.orchardName(), texts[0], alert.severity(),
                alert.generatedAt(), texts[1]);
    }

    static List<Recommendation> localizeRecommendations(List<Recommendation> recommendations) {
        if (recommendations == null || !Lang.en()) return recommendations;
        return recommendations.stream().map(WeatherTexts::localize).toList();
    }

    static Recommendation localize(Recommendation r) {
        if (r == null || !Lang.en() || r.title() == null) return r;
        if (r.title().startsWith(FAVORABLE_PREFIX)) {
            Matcher count = FAVORABLE_COUNT.matcher(r.title());
            Matcher dates = FAVORABLE_DATES.matcher(r.description() == null ? "" : r.description());
            if (!count.find() || !dates.find()) return r;
            int days = Integer.parseInt(count.group(1));
            return new Recommendation(r.id(),
                    "Favourable weather window · " + days + (days > 1 ? " days" : " day"),
                    "Little rain and moderate wind are expected, notably on " + dates.group(1)
                            + ". This weather indication does not replace the assessment of olive ripeness.",
                    r.priority(), r.generatedAt(),
                    "Consider harvesting between 8 a.m. and 11 a.m. and confirm conditions the day before.");
        }
        if (MONITOR_TITLE.equals(r.title())) {
            return new Recommendation(r.id(), "Monitor harvest conditions",
                    "The forecast does not meet the weather criteria used for a favourable slot. Local conditions may vary.",
                    r.priority(), r.generatedAt(), "Check the hourly forecast and reassess planning before harvesting.");
        }
        if (INSPECTION_TITLE.equals(r.title())) {
            return new Recommendation(r.id(), "Inspection after the rain",
                    "High rainfall totals are expected; paths and low-lying areas may be temporarily affected.",
                    r.priority(), r.generatedAt(), "Inspect access routes and runoff areas after the episode.");
        }
        return r;
    }
}
