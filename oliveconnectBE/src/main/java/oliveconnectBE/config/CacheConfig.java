package oliveconnectBE.config;

import oliveconnectBE.dto.AdminStatsDtos.AdminStatsResponse;
import oliveconnectBE.dto.OliveVarietyResponse;
import oliveconnectBE.dto.PublicOrchardResponse;
import oliveconnectBE.dto.PublicStatsResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.cache.CacheKeyPrefix;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Cache Redis (Render Key Value, ~25 Mo, sans persistance) : uniquement des données légères, recalculables et
 * identiques pour tous les utilisateurs autorisés. Aucune donnée de session, aucun jeton.
 * <p>
 * Chaque cache a son propre sérialiseur JSON typé (pas de typage polymorphe : un contenu Redis altéré ne peut pas
 * instancier une classe arbitraire). Les noms de cache non déclarés ici sont refusés.
 * <p>
 * Mode dégradé : toute erreur Redis (indisponible, délai dépassé, contenu illisible) est journalisée en WARN et
 * traitée comme une absence de cache — la méthode est exécutée normalement sur Cassandra.
 */
@Configuration
// Proxys de classe : des services sont injectés par leur classe concrète (ex. AdminStatsServiceImpl).
@EnableCaching(proxyTargetClass = true)
public class CacheConfig implements CachingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    public static final String KEY_PREFIX = "oliveconnect:";
    public static final Duration DEFAULT_TTL = Duration.ofMinutes(10);

    /** Chiffres clés de la page d'accueil publique. */
    public static final String PUBLIC_STATS = "publicStats";
    /** Vergers affichés sur la carte publique (coordonnées arrondies, sans agriculteur). */
    public static final String PUBLIC_ORCHARDS = "publicOrchards";
    /** Référentiel des variétés d'olives. */
    public static final String OLIVE_VARIETIES = "oliveVarieties";
    /** Statistiques de la coopérative (administrateur, responsable de collecte). */
    public static final String ADMIN_STATS = "adminStats";

    static final Map<String, Duration> TTLS = Map.of(
            PUBLIC_STATS, Duration.ofMinutes(10),
            PUBLIC_ORCHARDS, Duration.ofMinutes(15),
            OLIVE_VARIETIES, Duration.ofHours(1),
            ADMIN_STATS, Duration.ofMinutes(5));

    /** Mapper dédié au cache : dates java.time en ISO-8601, propriétés inconnues ignorées (évolution des DTO). */
    static JsonMapper cacheMapper() {
        return JsonMapper.builder()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
    }

    /** Type Java stocké dans chaque cache. */
    static Map<String, JavaType> valueTypes(JsonMapper mapper) {
        var types = mapper.getTypeFactory();
        return Map.of(
                PUBLIC_STATS, types.constructType(PublicStatsResponse.class),
                PUBLIC_ORCHARDS, types.constructCollectionType(List.class, PublicOrchardResponse.class),
                OLIVE_VARIETIES, types.constructCollectionType(List.class, OliveVarietyResponse.class),
                ADMIN_STATS, types.constructType(AdminStatsResponse.class));
    }

    static RedisCacheConfiguration configuration(Duration ttl, JsonMapper mapper, JavaType type) {
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .disableCachingNullValues()
                .computePrefixWith(CacheKeyPrefix.prefixed(KEY_PREFIX))
                .serializeKeysWith(SerializationPair.fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(mapper, type)));
    }

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        JsonMapper mapper = cacheMapper();
        Map<String, JavaType> types = valueTypes(mapper);
        RedisCacheManager.RedisCacheManagerBuilder builder = RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(RedisCacheConfiguration.defaultCacheConfig()
                        .entryTtl(DEFAULT_TTL)
                        .disableCachingNullValues()
                        .computePrefixWith(CacheKeyPrefix.prefixed(KEY_PREFIX)))
                .disableCreateOnMissingCache();
        types.forEach((name, type) -> builder.withCacheConfiguration(name, configuration(TTLS.get(name), mapper, type)));
        RedisCacheManager built = builder.build();
        return new RedisCacheManager(RedisCacheWriter.nonLockingRedisCacheWriter(connectionFactory),
                built.getDefaultCacheConfiguration(), types.keySet().stream().collect(java.util.stream.Collectors.toMap(
                        n -> n, n -> configuration(TTLS.get(n), mapper, types.get(n)))), false) {
            @Override
            protected Cache decorateCache(Cache cache) {
                return new HitMissLoggingCache(cache);
            }
        };
    }

    /** Journalise HIT/MISS de chaque lecture (niveau INFO) pour vérifier que Redis sert bien le cache. */
    static final class HitMissLoggingCache implements Cache {
        private final Cache delegate;

        HitMissLoggingCache(Cache delegate) { this.delegate = delegate; }

        @Override public String getName() { return delegate.getName(); }
        @Override public Object getNativeCache() { return delegate.getNativeCache(); }

        @Override
        public ValueWrapper get(Object key) {
            ValueWrapper value = delegate.get(key);
            log.info("[Cache] {} {} ({})", value == null ? "MISS" : "HIT", delegate.getName(), key);
            return value;
        }

        @Override public <T> T get(Object key, Class<T> type) { return delegate.get(key, type); }
        @Override public <T> T get(Object key, java.util.concurrent.Callable<T> loader) { return delegate.get(key, loader); }
        @Override public void put(Object key, Object value) { delegate.put(key, value); }
        @Override public ValueWrapper putIfAbsent(Object key, Object value) { return delegate.putIfAbsent(key, value); }
        @Override public void evict(Object key) { delegate.evict(key); }
        @Override public boolean evictIfPresent(Object key) { return delegate.evictIfPresent(key); }
        @Override public void clear() { delegate.clear(); }
        @Override public boolean invalidate() { return delegate.invalidate(); }
    }

    /**
     * Redis survit au redéploiement de l'application : les caches sont vidés une fois le démarrage terminé (après
     * les migrations et initialisations de catalogues, qui écrivent sans passer par les services). Sans Redis, un
     * avertissement est journalisé et le démarrage continue.
     */
    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    public ApplicationRunner clearCachesOnStartup(RedisCacheManager cacheManager) {
        return args -> TTLS.keySet().forEach(name -> {
            Cache cache = cacheManager.getCache(name);
            if (cache == null) return;
            try {
                cache.invalidate();   // synchrone (clear() peut être différé et masquer une erreur Redis)
            } catch (RuntimeException ex) {
                LoggingCacheErrorHandler.warn("vidage au démarrage", cache, null, ex);
            }
        });
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }

    /** Journalise les erreurs Redis sans les relancer : l'appelant lit alors directement la base. */
    static final class LoggingCacheErrorHandler implements CacheErrorHandler {

        @Override
        public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
            warn("lecture", cache, key, exception);
        }

        @Override
        public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
            warn("écriture", cache, key, exception);
        }

        @Override
        public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
            warn("invalidation", cache, key, exception);
        }

        @Override
        public void handleCacheClearError(RuntimeException exception, Cache cache) {
            warn("vidage", cache, null, exception);
        }

        static void warn(String operation, Cache cache, Object key, RuntimeException exception) {
            log.warn("[Cache] Redis indisponible ({} du cache {}{}) : {} — lecture directe en base.", operation,
                    cache == null ? "?" : cache.getName(), key == null ? "" : ", clé " + key,
                    exception.getClass().getSimpleName() + (exception.getMessage() == null ? "" : " " + exception.getMessage()));
        }
    }
}
