package com.stockpulse.common.cache;

import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.RedisSerializer;
import tools.jackson.databind.json.JsonMapper;

/**
 * Caching of values that are the same for every user and costly to put together.
 *
 * <p>A cache only ever saves work: a value that cannot be read from it is calculated, and one
 * that cannot be written to it is served anyway. A cache store that is down therefore slows the
 * application and does not break it.
 */
@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    static final String KEY_PREFIX = "stockpulse:";
    private static final int MAX_ENTRIES = 100;

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    @Bean
    @ConditionalOnProperty(name = "stockpulse.cache.store", havingValue = "memory", matchIfMissing = true)
    CacheManager memoryCacheManager(List<CacheSpec> caches) {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        // Only the declared caches exist; a misspelt name fails instead of caching without limits.
        manager.setCacheNames(List.of());
        for (CacheSpec cache : caches) {
            manager.registerCustomCache(cache.name(),
                    Caffeine.newBuilder().maximumSize(MAX_ENTRIES).expireAfterWrite(cache.timeToLive()).build());
        }
        return manager;
    }

    @Bean
    @ConditionalOnProperty(name = "stockpulse.cache.store", havingValue = "redis")
    CacheManager redisCacheManager(RedisConnectionFactory connectionFactory, JsonMapper jsonMapper,
                                   List<CacheSpec> caches) {
        RedisCacheManager.RedisCacheManagerBuilder builder = RedisCacheManager.builder(connectionFactory)
                .disableCreateOnMissingCache();
        for (CacheSpec cache : caches) {
            builder.withCacheConfiguration(cache.name(),
                    redisConfiguration(jsonMapper, cache.valueType(), cache.timeToLive()));
        }
        return builder.build();
    }

    static RedisCacheConfiguration redisConfiguration(JsonMapper jsonMapper, Class<?> type, Duration ttl) {
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .prefixCacheNameWith(KEY_PREFIX)
                .disableCachingNullValues()
                .serializeValuesWith(SerializationPair.fromSerializer(valueSerializer(jsonMapper, type)));
    }

    /** Values are stored as JSON of their declared type, in the format of the API. */
    public static <T> RedisSerializer<T> valueSerializer(JsonMapper jsonMapper, Class<T> type) {
        return new JacksonJsonRedisSerializer<>(jsonMapper, type);
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache {} could not be read ({}); calculating instead", cache.getName(), e.toString());
            }

            @Override
            public void handleCachePutError(RuntimeException e, Cache cache, Object key, Object value) {
                log.warn("Cache {} could not be written ({})", cache.getName(), e.toString());
            }

            @Override
            public void handleCacheEvictError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache {} could not be cleared ({}); its entries expire on their own", cache.getName(),
                        e.toString());
            }

            @Override
            public void handleCacheClearError(RuntimeException e, Cache cache) {
                log.warn("Cache {} could not be cleared ({}); its entries expire on their own", cache.getName(),
                        e.toString());
            }
        };
    }
}
