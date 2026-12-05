package oliveconnectBE.service.impl;

import oliveconnectBE.dao.MillRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.ReceiptByMillDayRepository;
import oliveconnectBE.dto.PublicStatsResponse;
import oliveconnectBE.entities.Mill;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.ReceiptByMillDay;
import oliveconnectBE.entities.enums.OrchardStatus;
import oliveconnectBE.config.CacheConfig;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Month;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Chiffres clés de la page d'accueil publique. Tout est calculé à partir des données
 * enregistrées : aucune valeur n'est estimée ni inventée.
 */
@Service
public class PublicStatsService {

    /** La campagne oléicole démarre le 1er octobre. */
    private static final Month SEASON_START_MONTH = Month.OCTOBER;

    private final OrchardRepository orchardRepository;
    private final MillRepository millRepository;
    private final ReceiptByMillDayRepository receiptRepository;

    public PublicStatsService(OrchardRepository orchardRepository, MillRepository millRepository,
                              ReceiptByMillDayRepository receiptRepository) {
        this.orchardRepository = orchardRepository;
        this.millRepository = millRepository;
        this.receiptRepository = receiptRepository;
    }

    @Cacheable(cacheNames = CacheConfig.PUBLIC_STATS, key = "'current'")
    public PublicStatsResponse stats() {
        List<Orchard> orchards = orchardRepository.findAll().stream()
                .filter(orchard -> orchard.getOrchardStatus() != OrchardStatus.INACTIVE)
                .toList();
        long mills = millRepository.findAll().stream().filter(Mill::isActive).count();

        LocalDate seasonStart = seasonStart(LocalDate.now());
        List<ReceiptByMillDay> receipts = receiptRepository.findAll().stream()
                .filter(receipt -> receipt.getKey() != null && receipt.getKey().getReceiptDay() != null
                        && !receipt.getKey().getReceiptDay().isBefore(seasonStart))
                .toList();
        Double harvested = receipts.isEmpty() ? null
                : receipts.stream().mapToDouble(ReceiptByMillDay::getWeightKg).sum();

        return new PublicStatsResponse(orchards.size(), mills, varieties(orchards), harvested, seasonStart);
    }

    static LocalDate seasonStart(LocalDate today) {
        int year = today.getMonthValue() >= SEASON_START_MONTH.getValue() ? today.getYear() : today.getYear() - 1;
        return LocalDate.of(year, SEASON_START_MONTH, 1);
    }

    /** Variétés distinctes déclarées sur les vergers actifs (champ texte séparé par des virgules). */
    private static List<String> varieties(List<Orchard> orchards) {
        Map<String, String> unique = new TreeMap<>();
        for (Orchard orchard : orchards) {
            if (orchard.getOliveVarieties() == null) continue;
            Arrays.stream(orchard.getOliveVarieties().split("[,;/]"))
                    .map(String::trim)
                    .filter(name -> !name.isEmpty())
                    .forEach(name -> unique.putIfAbsent(name.toLowerCase(Locale.ROOT), capitalize(name)));
        }
        return List.copyOf(unique.values());
    }

    private static String capitalize(String value) {
        return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
    }
}
