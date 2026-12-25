package com.ecommerce.web;

import com.ecommerce.dto.order.OrderDtos.ReturnResponse;
import com.ecommerce.enums.ReturnStatus;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.service.ReturnService;
import com.ecommerce.util.PageResponse;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

@Path("/api/v1/returns")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"CUSTOMER", "ADMIN", "MANAGER", "DELIVERY_PARTNER"})
public class ReturnResource {

    @Inject
    ReturnService returnService;

    @Inject
    CurrentUser currentUser;

    @GET
    public PageResponse<ReturnResponse> list(@QueryParam("status") ReturnStatus status,
                                             @QueryParam("page") @DefaultValue("0") int page,
                                             @QueryParam("size") @DefaultValue("10") int size) {
        return returnService.listMine(currentUser.requireUser().id, status, page, size);
    }

    @GET
    @Path("/{id}")
    public ReturnResponse get(@PathParam("id") Long id) {
        return returnService.getMine(currentUser.requireUser().id, id);
    }

    @POST
    @Path("/{id}/cancel")
    public ReturnResponse cancel(@PathParam("id") Long id) {
        return returnService.cancelMine(currentUser.requireUser().id, id);
    }
}
