package com.ecommerce.web;

import com.ecommerce.dto.cart.CartDtos.WishlistResponse;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.service.WishlistService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/v1/wishlist")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"CUSTOMER", "ADMIN", "MANAGER", "DELIVERY_PARTNER"})
public class WishlistResource {

    @Inject
    WishlistService wishlistService;

    @Inject
    CurrentUser currentUser;

    @GET
    public WishlistResponse get() {
        return wishlistService.get(currentUser.requireUser().id);
    }

    @POST
    @Path("/{productId}")
    public WishlistResponse add(@PathParam("productId") Long productId) {
        return wishlistService.add(currentUser.requireUser().id, productId);
    }

    @DELETE
    @Path("/{productId}")
    public WishlistResponse remove(@PathParam("productId") Long productId) {
        return wishlistService.remove(currentUser.requireUser().id, productId);
    }
}
