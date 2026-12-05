package oliveconnectBE.config;

import oliveconnectBE.dao.MillRepository;
import oliveconnectBE.dao.OliveVarietyRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.ReceiptByMillDayRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dto.AdminStatsDtos.AdminStatsResponse;
import oliveconnectBE.dto.OliveVarietyRequest;
import oliveconnectBE.dto.OliveVarietyResponse;
import oliveconnectBE.dto.PublicOrchardResponse;
import oliveconnectBE.dto.PublicStatsResponse;
import oliveconnectBE.entities.Mill;
import oliveconnectBE.entities.OliveVariety;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.TourAllKey;
import oliveconnectBE.entities.enums.MaturityStatus;
import oliveconnectBE.entities.enums.OrchardStatus;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.events.BusinessEventStore;
import oliveconnectBE.service.impl.AdminStatsServiceImpl;
import oliveconnectBE.service.impl.OliveVarietyServiceImpl;
import oliveconnectBE.service.impl.PublicStatsService;
import oliveconnectBE.service.impl.TourDurations;
import oliveconnectBE.service.impl.TourProjectionWriter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationRunner;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CacheConfigTests {

    /* ---------- Sérialisation JSON (sans Redis) ---------- */

    @SuppressWarnings("unchecked")
    private static RedisCacheManager manager() {
        RedisCacheManager manager = new CacheConfig().cacheManager(mock(org.springframework.data.redis.connection.RedisConnectionFactory.class));
        manager.afterPropertiesSet();
        return manager;
    }

    private static <T> T roundTrip(String cache, T value) {
        RedisCacheManager manager = manager();
        RedisCacheConfiguration config = manager.getCacheConfigurations().get(cache);
        assertNotNull(config, "cache non déclaré : " + cache);
        var pair = config.getValueSerializationPair();
        return (T) pair.read(pair.write(value));
    }

    @Test
    void everyCachedTypeSurvivesAJsonRoundTrip() {
        PublicStatsResponse stats = new PublicStatsResponse(12, 3, List.of("Chemlali", "Chétoui"), 15230.5, LocalDate.of(2026, 10, 1));
        assertEquals(stats, roundTrip(CacheConfig.PUBLIC_STATS, stats));

        List<PublicOrchardResponse> orchards = List.of(new PublicOrchardResponse("Jnen A", "Sfax", "Sakiet", new BigDecimal("2.50"),
                "Chemlali", 120, MaturityStatus.values()[0], OrchardStatus.ACTIVE, 34.74, 10.76));
        assertEquals(orchards, roundTrip(CacheConfig.PUBLIC_ORCHARDS, orchards));

        List<OliveVarietyResponse> varieties = List.of(new OliveVarietyResponse(UUID.randomUUID(), "Chemlali", true,
                Instant.parse("2026-01-02T10:15:30.123Z"), null));
        assertEquals(varieties, roundTrip(CacheConfig.OLIVE_VARIETIES, varieties));

        AdminStatsResponse admin = adminStats();
        assertEquals(admin, roundTrip(CacheConfig.ADMIN_STATS, admin));
    }

    @Test
    void cachesHaveTheirOwnTtlAndThePrefix() {
        RedisCacheManager manager = manager();
        CacheConfig.TTLS.forEach((name, ttl) -> {
            RedisCacheConfiguration config = manager.getCacheConfigurations().get(name);
            assertEquals(ttl, config.getTtlFunction().getTimeToLive(null, null));
            assertFalse(config.getAllowCacheNullValues());
            assertEquals("oliveconnect:" + name + "::", config.getKeyPrefixFor(name));
        });
        assertEquals(Duration.ofMinutes(5), CacheConfig.TTLS.get(CacheConfig.ADMIN_STATS));
        assertEquals(null, manager.getCache("unknownCache"));   // pas de cache implicite
    }

    @Test
    void adminStatsKeyDependsOnParametersDayAndLanguage() {
        LocalDate day = LocalDate.of(2026, 12, 4);
        String fr = AdminStatsServiceImpl.cacheKey("Season", null, " ", null, null, day);
        assertEquals("season|-|-|-|-|2026-12-04|fr", fr);
        assertNotEquals(fr, AdminStatsServiceImpl.cacheKey("season", null, null, null, null, day.plusDays(1)));
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        try {
            assertEquals("season|-|-|-|-|2026-12-04|en", AdminStatsServiceImpl.cacheKey("season", null, null, null, null, day));
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }

    /* ---------- Mode dégradé : Redis injoignable ---------- */

    @Configuration
    @EnableCaching
    static class UnreachableRedisConfig extends CacheConfig {
        @Bean
        LettuceConnectionFactory redisConnectionFactory() {
            // Port fermé : toute commande échoue rapidement.
            LettuceClientConfiguration client = LettuceClientConfiguration.builder()
                    .commandTimeout(Duration.ofMillis(500)).build();
            return new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", 1), client);
        }

        @Bean
        PublicStatsService publicStatsService() {
            return new PublicStatsService(orchards(), mock(MillRepository.class), mock(ReceiptByMillDayRepository.class));
        }

        @Bean
        OrchardRepository orchards() {
            return mock(OrchardRepository.class);
        }
    }

    @Test
    void applicationStartsAndReadsTheDatabaseWhenRedisIsDown() throws Exception {
        try (var context = new AnnotationConfigApplicationContext(UnreachableRedisConfig.class)) {
            // Le démarrage (vidage des caches compris) ne doit pas échouer.
            assertDoesNotThrow(() -> context.getBean("clearCachesOnStartup", ApplicationRunner.class).run(null));

            PublicStatsService service = context.getBean(PublicStatsService.class);
            assertNotNull(service.stats());
            assertNotNull(service.stats());
            // Pas de cache disponible : chaque appel lit la base, sans exception.
            verify(context.getBean(OrchardRepository.class), times(2)).findAll();
        }
    }

    @Test
    void errorHandlerNeverRethrows() {
        CacheErrorHandler handler = new CacheConfig().errorHandler();
        RuntimeException failure = new IllegalStateException("Redis down");
        var cache = new ConcurrentMapCacheManager("c").getCache("c");
        assertDoesNotThrow(() -> handler.handleCacheGetError(failure, cache, "k"));
        assertDoesNotThrow(() -> handler.handleCachePutError(failure, cache, "k", "v"));
        assertDoesNotThrow(() -> handler.handleCacheEvictError(failure, cache, "k"));
        assertDoesNotThrow(() -> handler.handleCacheClearError(failure, cache));
    }

    /* ---------- Annotations sur les services (cache en mémoire) ---------- */

    @Configuration
    @EnableCaching(proxyTargetClass = true)
    static class InMemoryCacheConfig implements CachingConfigurer {
        @Bean
        @Override
        public CacheManager cacheManager() {
            return new ConcurrentMapCacheManager(CacheConfig.TTLS.keySet().toArray(String[]::new));
        }

        @Bean
        OliveVarietyRepository oliveVarietyRepository() {
            OliveVarietyRepository repository = mock(OliveVarietyRepository.class);
            OliveVariety variety = new OliveVariety();
            variety.setId(UUID.randomUUID());
            variety.setLabel("Chemlali");
            variety.setActive(true);
            when(repository.findAll()).thenReturn(List.of(variety));
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            return repository;
        }

        @Bean
        OliveVarietyServiceImpl oliveVarietyService(OliveVarietyRepository repository) {
            return new OliveVarietyServiceImpl(repository);
        }
    }

    @Test
    void varietiesAreReadOnceThenEvictedOnWrite() {
        try (var context = new AnnotationConfigApplicationContext(InMemoryCacheConfig.class)) {
            OliveVarietyServiceImpl service = context.getBean(OliveVarietyServiceImpl.class);
            OliveVarietyRepository repository = context.getBean(OliveVarietyRepository.class);

            service.findActive();
            service.findActive();
            verify(repository, times(1)).findAll();          // 2e appel servi par le cache

            service.create(new OliveVarietyRequest("Chétoui", true));
            int afterCreate = org.mockito.Mockito.mockingDetails(repository).getInvocations().stream()
                    .filter(i -> i.getMethod().getName().equals("findAll")).toList().size();
            service.findActive();                             // cache invalidé : relecture
            assertEquals(afterCreate + 1, org.mockito.Mockito.mockingDetails(repository).getInvocations().stream()
                    .filter(i -> i.getMethod().getName().equals("findAll")).toList().size());
        }
    }

    /* ---------- Outils ---------- */

    private static AdminStatsResponse adminStats() {
        TourAllRepository tours = mock(TourAllRepository.class);
        ReceiptByMillDayRepository receipts = mock(ReceiptByMillDayRepository.class);
        MillRepository mills = mock(MillRepository.class);
        OrchardRepository orchards = mock(OrchardRepository.class);
        BusinessEventStore events = mock(BusinessEventStore.class);
        UUID orchardId = UUID.randomUUID();

        Mill mill = new Mill();
        mill.setId(UUID.randomUUID());
        mill.setName("Pressoir");
        mill.setDailyCapacityKg(1000);
        mill.setActive(true);
        Orchard orchard = new Orchard();
        orchard.setKey(new OrchardKey(UUID.randomUUID(), orchardId));
        orchard.setName("Jnen A");
        TourAll tour = new TourAll();
        Instant day = LocalDate.of(2026, 11, 10).atTime(9, 0).atZone(ResourceTime.ZONE).toInstant();
        tour.setKey(new TourAllKey(TourProjectionWriter.ALL_SCOPE, day, UUID.randomUUID()));
        tour.setStatus(TourStatus.COMPLETED);
        tour.setUpdatedAt(day);
        tour.setHarvestedQuantityKg(800);
        tour.setStops(new ArrayList<>(List.of(TourStop.builder().requestId(UUID.randomUUID()).orchardId(orchardId)
                .orchardName("Jnen A").harvestedQuantity(800.0).build())));

        when(tours.findByScopeBetween(any(), any(), any())).thenReturn(List.of(tour));
        when(mills.findAll()).thenReturn(List.of(mill));
        when(orchards.findAll()).thenReturn(List.of(orchard));
        when(events.timeline(any(), anyInt())).thenReturn(List.of());

        AdminStatsServiceImpl service = new AdminStatsServiceImpl(tours, receipts, mills, orchards, new TourDurations(events),
                "09-01", "01-31", 15, 90);
        return service.stats("month", null, null, null, null, LocalDate.of(2026, 11, 30));
    }
}
