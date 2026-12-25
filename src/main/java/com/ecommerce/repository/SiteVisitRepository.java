package com.ecommerce.repository;

import com.ecommerce.entity.SiteVisit;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;

@ApplicationScoped
public class SiteVisitRepository implements PanacheRepository<SiteVisit> {

    public long countPageViews() {
        return toLong(getEntityManager().createNativeQuery("SELECT COUNT(*) FROM site_visits").getSingleResult());
    }

    public long countPageViews(Instant from, Instant to) {
        return toLong(getEntityManager().createNativeQuery(
                        "SELECT COUNT(*) FROM site_visits WHERE created_at >= :from AND created_at < :to")
                .setParameter("from", from).setParameter("to", to).getSingleResult());
    }

    public long countDistinctVisitors() {
        return toLong(getEntityManager().createNativeQuery("SELECT COUNT(DISTINCT visitor_id) FROM site_visits").getSingleResult());
    }

    public long countDistinctVisitors(Instant from, Instant to) {
        return toLong(getEntityManager().createNativeQuery(
                        "SELECT COUNT(DISTINCT visitor_id) FROM site_visits WHERE created_at >= :from AND created_at < :to")
                .setParameter("from", from).setParameter("to", to).getSingleResult());
    }

    public long countSessions() {
        return toLong(getEntityManager().createNativeQuery(
                "SELECT COUNT(DISTINCT COALESCE(session_id, visitor_id)) FROM site_visits").getSingleResult());
    }

    public long countSessions(Instant from, Instant to) {
        return toLong(getEntityManager().createNativeQuery(
                        "SELECT COUNT(DISTINCT COALESCE(session_id, visitor_id)) FROM site_visits "
                                + "WHERE created_at >= :from AND created_at < :to")
                .setParameter("from", from).setParameter("to", to).getSingleResult());
    }

    /** Daily rows: [String yyyy-MM-dd, Long pageViews, Long uniqueVisitors, Long sessions]. */
    @SuppressWarnings("unchecked")
    public List<Object[]> dailyStats(Instant from, Instant to) {
        return getEntityManager().createNativeQuery(
                        "SELECT TO_CHAR(created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD') AS day, COUNT(*) AS page_views, "
                                + "COUNT(DISTINCT visitor_id) AS visitors, "
                                + "COUNT(DISTINCT COALESCE(session_id, visitor_id)) AS sessions "
                                + "FROM site_visits WHERE created_at >= :from AND created_at < :to "
                                + "GROUP BY 1 ORDER BY 1")
                .setParameter("from", from).setParameter("to", to).getResultList();
    }

    /** Top pages: [String path, Long views, Long uniqueVisitors]. */
    @SuppressWarnings("unchecked")
    public List<Object[]> topPages(Instant from, Instant to, int limit) {
        return getEntityManager().createNativeQuery(
                        "SELECT path, COUNT(*) AS views, COUNT(DISTINCT visitor_id) AS visitors "
                                + "FROM site_visits WHERE created_at >= :from AND created_at < :to "
                                + "GROUP BY path ORDER BY views DESC, path ASC LIMIT :lim")
                .setParameter("from", from).setParameter("to", to).setParameter("lim", limit)
                .getResultList();
    }

    private long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }
}
