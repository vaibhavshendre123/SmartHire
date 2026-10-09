package com.example.smarthire.dto.request;

import com.example.smarthire.enums.JobSort;

/**
 * The filters accepted by {@code GET /api/v1/jobs} and
 * {@code GET /api/v1/jobs/search}.
 *
 * <p>Every field is optional: an empty query object is exactly the public
 * "newest published jobs" listing the frontend already calls. Filtering
 * happens in the database (see {@code JobRepository#search}), never by
 * loading rows and filtering them in memory.</p>
 *
 * @param keyword   free text matched against title, description, skills and company
 * @param skill     fragment matched against the posting's required skills
 * @param location  fragment matched against the posting's location
 * @param experience the candidate's years of experience — returns postings
 *                  requiring no more than that (a posting that states no
 *                  requirement matches everyone)
 * @param sort      ordering, from a fixed allow-list
 */
public record JobQuery(String keyword,
                       String skill,
                       String location,
                       Integer experience,
                       JobSort sort) {

    public JobQuery {
        sort = sort == null ? JobSort.NEWEST : sort;
    }

    public static JobQuery empty() {
        return new JobQuery(null, null, null, null, JobSort.NEWEST);
    }

    /** True when no text filter was supplied — used to skip relevance sort. */
    public boolean hasNoKeyword() {
        return keyword == null || keyword.isBlank();
    }
}
