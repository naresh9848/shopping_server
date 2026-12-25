package com.ecommerce.repository;

import com.ecommerce.entity.AppSetting;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class AppSettingRepository implements PanacheRepository<AppSetting> {

    public Optional<AppSetting> findByKey(String key) {
        return find("key", key).firstResultOptional();
    }

    public List<AppSetting> listOrdered() {
        return find("order by key").list();
    }
}
