package com.example.aquaventure.repository.spec;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/** Small building blocks for the filtered admin/provider list endpoints. */
public final class Specs {

    /** Business time zone: all "date" filters and day buckets are Sri Lankan dates. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Colombo");

    private Specs() {
    }

    public static <T> Specification<T> all() {
        return (root, query, cb) -> cb.conjunction();
    }

    /** Case-insensitive "contains" across the given dotted attribute paths (e.g. "surfer.email"). */
    public static <T> Specification<T> search(String q, String... paths) {
        if (q == null || q.isBlank()) {
            return all();
        }
        String pattern = "%" + q.trim().toLowerCase() + "%";
        return (root, query, cb) -> {
            Predicate[] predicates = new Predicate[paths.length];
            for (int i = 0; i < paths.length; i++) {
                predicates[i] = cb.like(cb.lower(path(root, paths[i]).as(String.class)), pattern);
            }
            return cb.or(predicates);
        };
    }

    public static <T> Specification<T> eq(String path, Object value) {
        if (value == null) {
            return all();
        }
        return (root, query, cb) -> cb.equal(path(root, path), value);
    }

    public static <T> Specification<T> isNull(String path) {
        return (root, query, cb) -> cb.isNull(path(root, path));
    }

    /** Inclusive date range on an Instant attribute, using Sri Lankan local dates. */
    public static <T> Specification<T> between(String path, LocalDate from, LocalDate to) {
        Specification<T> spec = all();
        if (from != null) {
            Instant start = from.atStartOfDay(ZONE).toInstant();
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(path(root, path), start));
        }
        if (to != null) {
            Instant end = to.plusDays(1).atStartOfDay(ZONE).toInstant();
            spec = spec.and((root, query, cb) -> cb.lessThan(path(root, path), end));
        }
        return spec;
    }

    @SuppressWarnings("unchecked")
    public static <Y> Path<Y> path(Root<?> root, String dotted) {
        Path<?> p = root;
        for (String part : dotted.split("\\.")) {
            p = p.get(part);
        }
        return (Path<Y>) p;
    }
}
