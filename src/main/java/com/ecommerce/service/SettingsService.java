package com.ecommerce.service;

import com.ecommerce.config.AppProperties;
import com.ecommerce.dto.admin.AdminDtos.SettingResponse;
import com.ecommerce.dto.admin.AdminDtos.UpdateSettingsRequest;
import com.ecommerce.dto.common.StoreSettingsResponse;
import com.ecommerce.entity.AppSetting;
import com.ecommerce.exception.ApiException;
import com.ecommerce.repository.AppSettingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class SettingsService {

    public static final String RETURN_WINDOW_KEY = "return_window_days";

    @Inject
    AppSettingRepository appSettingRepository;

    @Inject
    AppProperties properties;

    @Inject
    AuditService auditService;

    @Transactional
    public StoreSettingsResponse storeSettings() {
        Map<String, String> values = appSettingRepository.listOrdered().stream()
                .collect(java.util.stream.Collectors.toMap(s -> s.key, s -> s.value, (a, b) -> a));
        return new StoreSettingsResponse(
                values.getOrDefault("store_name", "VV Boutique"),
                values.getOrDefault("store_tagline", "Everything you love, delivered."),
                values.getOrDefault("announcement", ""),
                values.getOrDefault("support_email", "support@vvboutique.local"),
                values.getOrDefault("support_phone", ""),
                values.getOrDefault("store_address", ""),
                returnWindowDays());
    }

    @Transactional
    public int returnWindowDays() {
        AppSetting setting = appSettingRepository.findByKey(RETURN_WINDOW_KEY).orElse(null);
        if (setting != null) {
            try {
                int parsed = Integer.parseInt(setting.value.trim());
                if (parsed >= 1 && parsed <= 365) {
                    return parsed;
                }
            } catch (NumberFormatException ignored) {
                // fall through to configured default
            }
        }
        return Math.max(1, properties.order().returnWindowDays());
    }

    @Transactional
    public List<SettingResponse> adminList() {
        return appSettingRepository.listOrdered().stream()
                .map(s -> new SettingResponse(s.key, s.value, s.description)).toList();
    }

    @Transactional
    public List<SettingResponse> update(UpdateSettingsRequest request, Long adminId) {
        Instant now = Instant.now();
        StringBuilder changed = new StringBuilder();
        for (Map.Entry<String, String> entry : request.settings().entrySet()) {
            String key = entry.getKey() == null ? null : entry.getKey().trim();
            if (key == null || key.isBlank() || key.length() > 80) {
                throw ApiException.badRequest("INVALID_SETTING_KEY", "Invalid setting key: " + entry.getKey());
            }
            String value = entry.getValue() == null ? "" : entry.getValue().trim();
            if (value.length() > 5000) {
                throw ApiException.badRequest("INVALID_SETTING_VALUE", "Setting value for '" + key + "' is too long");
            }
            if (RETURN_WINDOW_KEY.equals(key)) {
                int days;
                try {
                    days = Integer.parseInt(value);
                } catch (NumberFormatException e) {
                    throw ApiException.badRequest("INVALID_SETTING_VALUE", "Return window must be a whole number of days");
                }
                if (days < 1 || days > 365) {
                    throw ApiException.badRequest("INVALID_SETTING_VALUE", "Return window must be between 1 and 365 days");
                }
                value = String.valueOf(days);
            }
            AppSetting setting = appSettingRepository.findByKey(key).orElse(null);
            if (setting == null) {
                if (key.startsWith("store_") || key.startsWith("support_") || key.startsWith("announcement")) {
                    setting = new AppSetting();
                    setting.key = key;
                    setting.value = value;
                    setting.createdAt = now;
                    setting.updatedAt = now;
                    appSettingRepository.persist(setting);
                } else {
                    throw ApiException.badRequest("UNKNOWN_SETTING", "Unknown setting key: " + key);
                }
            } else {
                if (!setting.value.equals(value)) {
                    setting.value = value;
                    setting.updatedAt = now;
                }
            }
            if (changed.length() > 0) {
                changed.append(", ");
            }
            changed.append(key);
        }
        auditService.log(adminId, "SETTINGS_UPDATED", "AppSetting", null, "Updated settings: " + changed);
        return adminList();
    }
}
