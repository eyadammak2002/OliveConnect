package oliveconnectBE.service.impl;

import oliveconnectBE.dto.WeatherDtos.Alert;
import oliveconnectBE.dto.WeatherDtos.Daily;
import oliveconnectBE.dto.WeatherDtos.Recommendation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class WeatherTextsTests {

    @AfterEach
    void reset() {
        LocaleContextHolder.resetLocaleContext();
    }

    private static Recommendation favorable() {
        return new Recommendation(UUID.randomUUID(), WeatherTexts.FAVORABLE_PREFIX + "3 jour(s)",
                "Peu de pluie et vent modéré sont prévus notamment le 2026-12-03, 2026-12-04. "
                        + "Cette indication météo ne remplace pas l’évaluation de la maturité des olives.",
                "low", "2026-12-02T08:00:00Z", "Envisagez une récolte entre 8 h et 11 h et confirmez les conditions la veille.");
    }

    @Test
    void frenchStaysAsStored() {
        Recommendation stored = favorable();
        assertThat(WeatherTexts.localize(stored)).isSameAs(stored);
        assertThat(WeatherTexts.conditionFr(61)).isEqualTo("Pluie");
    }

    @Test
    void englishTranslatesTextsButKeepsDataAndCodes() {
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        Recommendation stored = favorable();
        Recommendation en = WeatherTexts.localize(stored);
        assertThat(en.id()).isEqualTo(stored.id());
        assertThat(en.priority()).isEqualTo("low");
        assertThat(en.title()).isEqualTo("Favourable weather window · 3 days");
        assertThat(en.description()).contains("notably on 2026-12-03, 2026-12-04.");

        Alert alert = new Alert(UUID.randomUUID(), "GEL", "Verger El Jem", "texte", "medium", "2026-12-02T08:00:00Z", "prévention");
        Alert enAlert = WeatherTexts.localize(alert);
        assertThat(enAlert.type()).isEqualTo("GEL");
        assertThat(enAlert.orchardName()).isEqualTo("Verger El Jem");
        assertThat(enAlert.description()).startsWith("Near-freezing");

        Alert unknown = new Alert(UUID.randomUUID(), "AUTRE", "V", "texte libre", "low", "2026-12-02T08:00:00Z", "p");
        assertThat(WeatherTexts.localize(unknown)).isSameAs(unknown);

        Daily day = new Daily("2026-12-03", 8, 18, 61, "Pluie", 4, 70, 80, 20, 3, "", "");
        assertThat(WeatherTexts.localizeDaily(List.of(day)).get(0).condition()).isEqualTo("Rain");
        assertThat(WeatherTexts.localizeDaily(List.of(day)).get(0).precipitation()).isEqualTo(4);
    }
}
