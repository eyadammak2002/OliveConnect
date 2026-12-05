package oliveconnectBE.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import java.util.List;
import java.util.Locale;

/**
 * Langue des textes calculés par le serveur (libellés d'indicateurs, recommandations, périmètres…), choisie
 * d'après l'en-tête {@code Accept-Language} envoyé par l'interface : français par défaut, anglais sur demande.
 * Les valeurs métier enregistrées (statuts, quantités) ne sont jamais traduites.
 */
@Configuration
public class Lang {

    public static final Locale FRENCH = Locale.FRENCH;

    @Bean
    public LocaleResolver localeResolver() {
        AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver();
        resolver.setSupportedLocales(List.of(Locale.FRENCH, Locale.ENGLISH));
        resolver.setDefaultLocale(FRENCH);
        return resolver;
    }

    /** true si la requête courante demande l'anglais. */
    public static boolean en() {
        // Hors requête HTTP (tâches, tests), aucun contexte : français, jamais la langue par défaut de la JVM.
        var context = LocaleContextHolder.getLocaleContext();
        Locale locale = context == null ? null : context.getLocale();
        return locale != null && "en".equals(locale.getLanguage());
    }

    /** Texte dans la langue de la requête courante. */
    public static String tr(String fr, String en) {
        return en() ? en : fr;
    }

    /** Formats numériques de la langue courante (« 1 245,75 » / « 1,245.75 »). */
    public static Locale numberLocale() {
        return en() ? Locale.US : Locale.FRANCE;
    }
}
