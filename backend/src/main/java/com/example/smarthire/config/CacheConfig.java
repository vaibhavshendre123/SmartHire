package com.example.smarthire.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.slf4j.Logger;import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Cache wiring.
 *
 * <h2>What is cached, and why that is safe</h2>
 *
 * <p>Only two things, both of which are <b>public, caller-independent</b>
 * reads:</p>
 *
 * <ul>
 *   <li>{@code published-jobs} — the response for a PUBLISHED job, by id.</li>
 *   <li>{@code job-searches} — a rendered page of the public listing.</li>
 * </ul>
 *
 * <p>Deliberately <b>not</b> cached: anything whose contents depend on who is
 * asking. {@code JobService.visibleJob} lets an owning recruiter or an admin
 * read their own DRAFT; a shared cache entry for that id would hand the draft
 * to the next anonymous visitor. That rule is enforced at the call site in
 * {@code JobService} — only published jobs reach the cacheable method — and
 * the comment there explains it, because this is the one place where a cache
 * would turn an authorization decision into a data leak.</p>
 *
 * <h2>Bounded on purpose</h2>
 *
 * <p>Caffeine is used instead of the JDK map specifically for eviction: a
 * plain {@code ConcurrentMap} has no size limit and no TTL, so a listing
 * endpoint with query-string filters becomes an unbounded memory leak the
 * moment it is public. Both caches below have a maximum size and a time to
 * live, so the worst case is serving slightly stale data for one TTL window —
 * never an OOM.</p>
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String PUBLISHED_JOBS = "published-jobs";
    public static final String JOB_SEARCHES = "job-searches";

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    private final boolean enabled;
    private final Duration ttl;
    private final long maximumSize;

    public CacheConfig(@Value("${cache.enabled:true}") boolean enabled,
                       @Value("${cache.ttl-seconds:60}") long ttlSeconds,
                       @Value("${cache.maximum-size:2000}") long maximumSize) {
        this.enabled = enabled;
        this.ttl = Duration.ofSeconds(ttlSeconds);
        this.maximumSize = maximumSize;
    }

    @Bean
    public CacheManager cacheManager() {
        if (!enabled) {
            // Still a CacheManager, so @Cacheable stays a no-op that behaves
            // identically rather than throwing — which means disabling the
            // cache cannot change which code paths run, only whether results
            // are memoised. That is what makes CACHE_ENABLED=false usable for
            // an honest A/B benchmark.
            log.warn("Caching is DISABLED (cache.enabled=false) - every request hits the database");
            return new org.springframework.cache.concurrent.ConcurrentMapCacheManager();
        }

        CaffeineCacheManager manager = new CaffeineCacheManager(PUBLISHED_JOBS, JOB_SEARCHES);
        // setCaffeine(...) rather than setCacheSpecification(String): the spec
        // form takes a Caffeine DSL string, which cannot express recordStats()
        // cleanly. Building the instance here also keeps the bounds in one
        // place, next to the comment explaining why they exist.
        manager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(maximumSize)
                .expireAfterWrite(ttl)
                // Record stats so a cache that is configured but never hit is
                // detectable rather than silently useless.
                .recordStats());
        log.info("Caching enabled: ttl={}s, maximumSize={}", ttl.toSeconds(), maximumSize);
        return manager;
    }
}
