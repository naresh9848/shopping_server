package com.ecommerce.web;

import com.ecommerce.dto.admin.AdminDtos.ShipmentAdminResponse;
import com.ecommerce.dto.admin.AdminDtos.UpdateShipmentStatusRequest;
import com.ecommerce.dto.common.MessageResponse;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.security.SecurityRoles;
import com.ecommerce.service.OrderService;
import com.ecommerce.util.PageResponse;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

@Path("/api/v1/delivery")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed(SecurityRoles.DELIVERY_PARTNER)
public class DeliveryResource {

    @Inject
    OrderService orderService;

    @Inject
    CurrentUser currentUser;

    @GET
    @Path("/shipments")
    public PageResponse<ShipmentAdminResponse> shipments(@QueryParam("status") com.ecommerce.enums.ShipmentStatus status,
                                                         @QueryParam("page") @jakarta.ws.rs.DefaultValue("0") int page,
                                                         @QueryParam("size") @jakarta.ws.rs.DefaultValue("20") int size) {
        return orderService.partnerShipments(currentUser.requireUser().id, status, page, size);
    }

    @PUT
    @Path("/shipments/order/{orderId}/status")
    public ShipmentAdminResponse updateStatus(@PathParam("orderId") Long orderId, @Valid UpdateShipmentStatusRequest request) {
        return orderService.updateShipmentStatusByOrder(orderId, request, currentUser.requireUser().id, true);
    }
}
