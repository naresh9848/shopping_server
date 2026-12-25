package com.ecommerce.web;

import com.ecommerce.dto.checkout.CheckoutDtos.CheckoutSummaryResponse;
import com.ecommerce.dto.checkout.CheckoutDtos.CheckoutValidateRequest;
import com.ecommerce.dto.checkout.CheckoutDtos.PlaceOrderRequest;
import com.ecommerce.dto.checkout.CheckoutDtos.PlaceOrderResponse;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.service.CheckoutService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api/v1/checkout")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"CUSTOMER", "ADMIN", "MANAGER", "DELIVERY_PARTNER"})
public class CheckoutResource {

    @Inject
    CheckoutService checkoutService;

    @Inject
    CurrentUser currentUser;

    @POST
    @Path("/summary")
    public CheckoutSummaryResponse summary(CheckoutValidateRequest request) {
        return checkoutService.summary(currentUser.requireUser().id,
                request == null ? new CheckoutValidateRequest(null, null, null) : request);
    }

    @POST
    @Path("/place-order")
    public Response placeOrder(@Valid PlaceOrderRequest request) {
        PlaceOrderResponse response = checkoutService.placeOrder(currentUser.requireUser().id, request);
        return Response.status(Response.Status.CREATED).entity(response).build();
    }
}
