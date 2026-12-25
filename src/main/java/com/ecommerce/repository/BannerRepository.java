package com.ecommerce.repository;

import com.ecommerce.entity.Banner;
import com.ecommerce.enums.BannerPosition;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class BannerRepository implements PanacheRepository<Banner> {

    public List<Banner> findActiveNow(BannerPosition position, Instant now) {
        if (position == null) {
            return find("deletedAt is null and active = true "
                    + "and (startDate is null or startDate <= ?1) and (endDate is null or endDate >= ?1) "
                    + "order by position asc, sortOrder asc, id asc", now).list();
        }
        return find("deletedAt is null and active = true and position = ?1 "
                + "and (startDate is null or startDate <= ?2) and (endDate is null or endDate >= ?2) "
                + "order by sortOrder asc, id asc", position, now).list();
    }

    public List<Banner> findAllNotDeleted() {
        return find("deletedAt is null order by position asc, sortOrder asc, id asc").list();
    }

    public Optional<Banner> findByIdNotDeleted(Long id) {
        return find("id = ?1 and deletedAt is null", id).firstResultOptional();
    }
}
