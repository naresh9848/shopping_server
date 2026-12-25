package com.ecommerce.web;

import com.ecommerce.dto.catalog.CatalogDtos.CategoryResponse;
import com.ecommerce.service.CategoryService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

@Path("/api/v1/categories")
@Produces(MediaType.APPLICATION_JSON)
public class CategoryResource {

    @Inject
    CategoryService categoryService;

    @GET
    public List<CategoryResponse> tree() {
        return categoryService.tree(false);
    }

    @GET
    @Path("/{slug}")
    public CategoryResponse bySlug(@PathParam("slug") String slug) {
        return categoryService.getBySlug(slug);
    }

    @GET
    @Path("/id/{id}")
    public CategoryResponse byId(@PathParam("id") Long id) {
        return categoryService.getById(id);
    }
}
