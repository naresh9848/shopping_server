package com.ecommerce.web;

import com.ecommerce.dto.admin.AdminDtos.BannerResponse;
import com.ecommerce.enums.BannerPosition;
import com.ecommerce.service.BannerService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

@Path("/api/v1/banners")
@Produces(MediaType.APPLICATION_JSON)
public class BannerResource {

    @Inject
    BannerService bannerService;

    @GET
    public List<BannerResponse> list(@QueryParam("position") BannerPosition position) {
        return bannerService.publicBanners(position);
    }
}
