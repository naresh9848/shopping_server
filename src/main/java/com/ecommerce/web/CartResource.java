package com.ecommerce.web;

import com.ecommerce.dto.cart.CartDtos.AddToCartRequest;
import com.ecommerce.dto.cart.CartDtos.CartResponse;
import com.ecommerce.dto.cart.CartDtos.MergeCartRequest;
import com.ecommerce.dto.cart.CartDtos.UpdateCartItemRequest;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.service.CartService;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/v1/cart")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class CartResource {

    @Inject
    CartService cartService;

    @Inject
    CurrentUser currentUser;

    @GET
    public CartResponse getCart(@HeaderParam("X-Guest-Token") String guestToken) {
        return cartService.getCart(currentUser.idOrNull(), guestToken);
    }

    @POST
    @Path("/items")
    public CartResponse addItem(@Valid AddToCartRequest request,
                                @HeaderParam("X-Guest-Token") String guestToken,
                                @HeaderParam("X-Visitor-Id") String visitorId) {
        return cartService.addItem(currentUser.idOrNull(), guestToken, request, visitorId);
    }

    @PUT
    @Path("/items/{itemId}")
    public CartResponse updateItem(@PathParam("itemId") Long itemId, @Valid UpdateCartItemRequest request,
                                   @HeaderParam("X-Guest-Token") String guestToken) {
        return cartService.updateItem(currentUser.idOrNull(), guestToken, itemId, request.quantity());
    }

    @DELETE
    @Path("/items/{itemId}")
    public CartResponse removeItem(@PathParam("itemId") Long itemId, @HeaderParam("X-Guest-Token") String guestToken) {
        return cartService.removeItem(currentUser.idOrNull(), guestToken, itemId);
    }

    @DELETE
    public CartResponse clear(@HeaderParam("X-Guest-Token") String guestToken) {
        return cartService.clearCart(currentUser.idOrNull(), guestToken);
    }

    @POST
    @Path("/merge")
    public CartResponse merge(@Valid MergeCartRequest request) {
        return cartService.mergeGuestCart(currentUser.requireUser().id, request.guestToken());
    }
}
