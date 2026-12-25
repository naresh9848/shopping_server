package com.ecommerce.web;

import com.ecommerce.dto.catalog.CatalogDtos.BrandResponse;
import com.ecommerce.service.BrandService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

@Path("/api/v1/brands")
@Produces(MediaType.APPLICATION_JSON)
public class BrandResource {

    @Inject
    BrandService brandService;

    @GET
    public List<BrandResponse> list() {
        return brandService.list(false);
    }
}
