package com.example.smarthire.service;

import com.example.smarthire.config.CacheConfig;
import com.example.smarthire.dto.response.JobResponse;
import com.example.smarthire.entity.Job;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

/**
 * Caches the <b>published</b> job response, by id.
 *
 * <h2>Why this is a separate bean</h2>
 *
 * <p>Spring caches work through a proxy. When {@code JobService} calls its own
 * {@code @Cacheable} method, the call never leaves the object, the proxy is
 * bypassed, and the annotation silently does nothing — no error, no warning,
 * just a cache that is configured, enabled, and never hit. Splitting the
 * cacheable method into its own bean makes the proxy unavoidable, because the
 * call has to travel through the injected reference.</p>
 *
 * <p>This is not a style preference. Self-invocation is the single most common
 * reason "why is my cache hit rate zero" becomes an afternoon.</p>
 *
 * <h2>Why only published jobs</h2>
 *
 * <p>Visibility of an unpublished posting depends on the caller: an owner or
 * an admin may read their own draft, nobody else may. A cache entry is shared
 * by every caller, so caching a draft under its id would serve it to the next
 * anonymous visitor — converting an authorization check into a data leak, and
 * intermittently enough that it would probably survive testing. {@code
 * JobService} therefore routes PUBLISHED jobs here and maps everything else
 * directly; see {@code JobService#getJobById}.</p>
 *
 * <h2>No circular dependency</h2>
 *
 * <p>This bean deliberately has no reference to {@code JobService}. The
 * mapping is reached through the static {@code JobService.toResponse}, which
 * is safe precisely because it is a pure function of the entity. Injecting
 * the service instead would create the cycle {@code JobService →
 * JobCacheService → JobService}, which Spring refuses to construct — and the
 * fix for that is usually {@code @Lazy}, a trick that hides the cycle rather
 * than removing it.</p>
 */
@Service
public class JobCacheService {

    /**
     * The public response for a published job.
     *
     * <p>Takes the entity rather than an id, so the cacheable method performs
     * no lookup of its own: the caller has already loaded and authorised the
     * row, and this method exists purely to memoise the mapping. That also
     * means a cache miss costs a field read instead of a query.</p>
     */
    @Cacheable(cacheNames = CacheConfig.PUBLISHED_JOBS,
            key = "T(com.example.smarthire.util.CacheKeys).job(#job.id)",
            unless = "#result == null")
    public JobResponse publishedJob(Job job) {
        return JobService.toResponse(job);
    }
}
