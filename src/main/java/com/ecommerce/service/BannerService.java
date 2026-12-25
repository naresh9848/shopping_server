package com.ecommerce.service;

import com.ecommerce.dto.admin.AdminDtos.BannerRequest;
import com.ecommerce.dto.admin.AdminDtos.BannerResponse;
import com.ecommerce.entity.Banner;
import com.ecommerce.enums.BannerPosition;
import com.ecommerce.exception.ApiException;
import com.ecommerce.repository.BannerRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;

@ApplicationScoped
public class BannerService {

    @Inject
    BannerRepository bannerRepository;

    @Inject
    AuditService auditService;

    @Transactional
    public List<BannerResponse> publicBanners(BannerPosition position) {
        return bannerRepository.findActiveNow(position, Instant.now()).stream().map(this::toResponse).toList();
    }

    @Transactional
    public List<BannerResponse> adminList() {
        return bannerRepository.findAllNotDeleted().stream().map(this::toResponse).toList();
    }

    @Transactional
    public BannerResponse create(BannerRequest request, Long adminId) {
        validate(request);
        Banner banner = new Banner();
        apply(banner, request);
        bannerRepository.persist(banner);
        auditService.log(adminId, "BANNER_CREATED", "Banner", String.valueOf(banner.id), "Banner '" + banner.title + "' created");
        return toResponse(banner);
    }

    @Transactional
    public BannerResponse update(Long id, BannerRequest request, Long adminId) {
        Banner banner = require(id);
        validate(request);
        apply(banner, request);
        auditService.log(adminId, "BANNER_UPDATED", "Banner", String.valueOf(banner.id), "Banner '" + banner.title + "' updated");
        return toResponse(banner);
    }

    @Transactional
    public void delete(Long id, Long adminId) {
        Banner banner = require(id);
        banner.deletedAt = Instant.now();
        banner.active = false;
        auditService.log(adminId, "BANNER_DELETED", "Banner", String.valueOf(banner.id), "Banner '" + banner.title + "' deleted");
    }

    private Banner require(Long id) {
        return bannerRepository.findByIdNotDeleted(id)
                .orElseThrow(() -> ApiException.notFound("BANNER_NOT_FOUND", "Banner not found"));
    }

    private void validate(BannerRequest request) {
        if (request.startDate() != null && request.endDate() != null && !request.endDate().isAfter(request.startDate())) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "End date must be after the start date");
        }
    }

    private void apply(Banner banner, BannerRequest request) {
        banner.title = request.title().trim();
        banner.subtitle = trimToNull(request.subtitle());
        banner.imageUrl = trimToNull(request.imageUrl());
        banner.linkUrl = trimToNull(request.linkUrl());
        banner.ctaLabel = trimToNull(request.ctaLabel());
        banner.position = request.position();
        banner.sortOrder = request.sortOrder() == null ? 0 : request.sortOrder();
        banner.active = request.active() == null || request.active();
        banner.startDate = request.startDate();
        banner.endDate = request.endDate();
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private BannerResponse toResponse(Banner banner) {
        return new BannerResponse(
                banner.id,
                banner.title,
                banner.subtitle,
                banner.imageUrl,
                banner.linkUrl,
                banner.ctaLabel,
                banner.position.name(),
                banner.sortOrder,
                banner.active,
                banner.startDate,
                banner.endDate,
                banner.createdAt);
    }
}
