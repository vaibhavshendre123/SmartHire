package com.example.smarthire.repository;

import com.example.smarthire.dto.request.JobQuery;
import com.example.smarthire.entity.Job;
import com.example.smarthire.enums.JobSort;
import com.example.smarthire.enums.JobStatus;
import com.example.smarthire.util.LikePatterns;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Turns a {@link JobQuery} into predicates — the single place where job
 * search is defined.
 *
 * <h2>Why a Specification</h2>
 * <p>Filters are added only when present, every user value is bound as a
 * parameter (never concatenated into SQL), and the sort is chosen from
 * {@link JobSort} rather than from a field name in the request. The old
 * approach — one fixed query per filter combination — cannot express
 * "keyword AND skill AND location AND experience" without either loading the
 * table and filtering in Java or growing a combinatorial set of queries.</p>
 *
 * <h2>Visibility</h2>
 * <p>Only {@code PUBLISHED} rows are ever eligible. A recruiter's own drafts
 * are reached through a different, ownership-checked endpoint.</p>
 */
public final class JobSpecifications {

    /** LIKE escape character; matches the escaping done in {@code LikePatterns}. */
    private static final char ESCAPE = '\\';

    private JobSpecifications() {
    }

    public static Specification<Job> from(JobQuery query) {
        JobQuery safe = query == null ? JobQuery.empty() : query;
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), JobStatus.PUBLISHED));

            if (notBlank(safe.keyword())) {
                String pattern = LikePatterns.contains(safe.keyword());
                predicates.add(cb.or(
                        like(cb, root.get("title"), pattern),
                        like(cb, root.get("description"), pattern),
                        like(cb, root.get("requiredSkills"), pattern),
                        like(cb, root.get("recruiter").get("companyName"), pattern)));
            }
            if (notBlank(safe.skill())) {
                predicates.add(like(cb, root.get("requiredSkills"), LikePatterns.contains(safe.skill())));
            }
            if (notBlank(safe.location())) {
                predicates.add(like(cb, root.get("location"), LikePatterns.contains(safe.location())));
            }
            if (safe.experience() != null) {
                // A posting that never stated a requirement is not a miss.
                predicates.add(cb.or(
                        cb.isNull(root.get("experienceRequired")),
                        cb.lessThanOrEqualTo(root.get("experienceRequired"), safe.experience())));
            }

            applyOrdering(root, cq, cb, safe);
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * Ordering lives in the specification for relevance (it needs to score
     * columns) and in the {@link Sort} for the simple cases.
     *
     * <p>Count queries carry {@code Long} as their result type and must not be
     * ordered — the count only needs the same predicates.</p>
     */
    private static void applyOrdering(Root<Job> root,
                                      CriteriaQuery<?> cq,
                                      CriteriaBuilder cb,
                                      JobQuery query) {
        if (cq == null || Long.class.equals(cq.getResultType())) {
            return;
        }
        if (query.sort() == JobSort.OLDEST) {
            cq.orderBy(cb.asc(root.get("createdAt")));
            return;
        }
        if (query.sort() == JobSort.RELEVANT && !query.hasNoKeyword()) {
            String pattern = LikePatterns.contains(query.keyword());
            cq.orderBy(
                    cb.desc(hit(cb, root.get("title"), pattern)),
                    cb.desc(hit(cb, root.get("requiredSkills"), pattern)),
                    cb.desc(hit(cb, root.get("recruiter").get("companyName"), pattern)),
                    cb.desc(root.get("createdAt")));
            return;
        }
        cq.orderBy(cb.desc(root.get("createdAt")));
    }

    /**
     * 1 when the column contains the keyword, else 0 — deterministic and
     * explainable (a "relevance" order nobody can reproduce is worse than no
     * relevance order at all).
     */
    private static Expression<?> hit(CriteriaBuilder cb,
                                     Expression<String> column,
                                     String pattern) {
        return cb.selectCase().when(like(cb, column, pattern), 1).otherwise(0);
    }

    private static Predicate like(CriteriaBuilder cb, Expression<String> column, String pattern) {
        return cb.like(cb.lower(column), pattern, ESCAPE);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
