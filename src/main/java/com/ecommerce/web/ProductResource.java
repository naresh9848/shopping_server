package com.ecommerce.web;

import com.ecommerce.dto.catalog.CatalogDtos.ProductDetailResponse;
import com.ecommerce.dto.catalog.CatalogDtos.ProductFacetsResponse;
import com.ecommerce.dto.catalog.CatalogDtos.ProductSummaryResponse;
import com.ecommerce.dto.review.ReviewDtos.ReviewPageResponse;
import com.ecommerce.dto.review.ReviewDtos.ReviewRequest;
import com.ecommerce.dto.review.ReviewDtos.ReviewResponse;
import com.ecommerce.dto.review.ReviewDtos.ReviewSummaryResponse;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.service.ProductService;
import com.ecommerce.service.ReviewService;
import com.ecommerce.util.PageResponse;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

import java.math.BigDecimal;
import java.util.List;

@Path("/api/v1/products")
@Produces(MediaType.APPLICATION_JSON)
public class ProductResource {

    @Inject
    ProductService productService;

    @Inject
    ReviewService reviewService;

    @Inject
    CurrentUser currentUser;

    @GET
    public PageResponse<ProductSummaryResponse> search(
            @QueryParam("q") String q,
            @QueryParam("category") String categorySlug,
            @QueryParam("categorySlug") String categorySlugAlias,
            @QueryParam("categoryId") Long categoryId,
            @QueryParam("brandIds") List<Long> brandIds,
            @QueryParam("brand") List<Long> brandIdsAlias,
            @QueryParam("minPrice") BigDecimal minPrice,
            @QueryParam("maxPrice") BigDecimal maxPrice,
            @QueryParam("minRating") BigDecimal minRating,
            @QueryParam("inStockOnly") @DefaultValue("false") boolean inStockOnly,
            @QueryParam("featuredOnly") @DefaultValue("false") boolean featuredOnly,
            @QueryParam("discountedOnly") @DefaultValue("false") boolean discountedOnly,
            @QueryParam("sort") String sort,
            @QueryParam("page") @DefaultValue("0") int page,
            @QueryParam("size") @DefaultValue("12") int size) {
        List<Long> brands = brandIds != null && !brandIds.isEmpty() ? brandIds : brandIdsAlias;
        String slug = categorySlug != null && !categorySlug.isBlank() ? categorySlug : categorySlugAlias;
        return productService.storefrontSearch(q, slug, categoryId, brands, minPrice, maxPrice, minRating,
                inStockOnly, featuredOnly, discountedOnly, sort, page, size);
    }

    @GET
    @Path("/featured")
    public List<ProductSummaryResponse> featured(@QueryParam("limit") @DefaultValue("8") int limit) {
        return productService.featured(limit);
    }

    @GET
    @Path("/new-arrivals")
    public List<ProductSummaryResponse> newArrivals(@QueryParam("limit") @DefaultValue("8") int limit) {
        return productService.newArrivals(limit);
    }

    @GET
    @Path("/best-sellers")
    public List<ProductSummaryResponse> bestSellers(@QueryParam("limit") @DefaultValue("8") int limit) {
        return productService.bestSellers(limit);
    }

    @GET
    @Path("/discounted")
    public List<ProductSummaryResponse> discounted(@QueryParam("limit") @DefaultValue("8") int limit) {
        return productService.discounted(limit);
    }

    @GET
    @Path("/facets")
    public ProductFacetsResponse facets(@QueryParam("category") String categorySlug) {
        return productService.facets(categorySlug);
    }

    @GET
    @Path("/id/{id}/related")
    public List<ProductSummaryResponse> related(@PathParam("id") Long id, @QueryParam("limit") @DefaultValue("8") int limit) {
        return productService.related(id, limit);
    }

    @GET
    @Path("/{slug}")
    public ProductDetailResponse detail(@PathParam("slug") String slug,
                                        @QueryParam("preview") @DefaultValue("false") boolean preview,
                                        @Context UriInfo uriInfo) {
        boolean canPreview = preview && currentUser.hasAnyRole(com.ecommerce.enums.RoleName.ADMIN, com.ecommerce.enums.RoleName.MANAGER);
        return productService.storefrontDetail(slug, canPreview);
    }

    @GET
    @Path("/{productId}/reviews")
    public ReviewPageResponse reviews(@PathParam("productId") Long productId,
                                      @QueryParam("rating") Integer rating,
                                      @QueryParam("sort") String sort,
                                      @QueryParam("page") @DefaultValue("0") int page,
                                      @QueryParam("size") @DefaultValue("10") int size) {
        return reviewService.listForProduct(productId, rating, sort, page, size, currentUser.idOrNull());
    }

    @GET
    @Path("/{productId}/reviews/summary")
    public ReviewSummaryResponse reviewSummary(@PathParam("productId") Long productId) {
        return reviewService.summaryFor(productId);
    }

    @POST
    @Path("/{productId}/reviews")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response createReview(@PathParam("productId") Long productId, @Valid ReviewRequest request) {
        ReviewResponse response = reviewService.create(currentUser.requireUser().id, productId, request);
        return Response.status(Response.Status.CREATED).entity(response).build();
    }
}
