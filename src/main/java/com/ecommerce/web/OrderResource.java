package com.ecommerce.web;

import com.ecommerce.dto.order.OrderDtos.CancelOrderRequest;
import com.ecommerce.dto.order.OrderDtos.CreateReturnRequest;
import com.ecommerce.dto.order.OrderDtos.OrderDetailResponse;
import com.ecommerce.dto.order.OrderDtos.OrderSummaryResponse;
import com.ecommerce.dto.order.OrderDtos.OrderTrackingResponse;
import com.ecommerce.dto.order.OrderDtos.ReturnResponse;
import com.ecommerce.enums.OrderStatus;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.service.OrderService;
import com.ecommerce.service.ReturnService;
import com.ecommerce.util.PageResponse;
import jakarta.annotation.security.RolesAllowed;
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
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api/v1/orders")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"CUSTOMER", "ADMIN", "MANAGER", "DELIVERY_PARTNER"})
public class OrderResource {

    @Inject
    OrderService orderService;

    @Inject
    ReturnService returnService;

    @Inject
    CurrentUser currentUser;

    @GET
    public PageResponse<OrderSummaryResponse> list(@QueryParam("status") OrderStatus status,
                                                   @QueryParam("page") @DefaultValue("0") int page,
                                                   @QueryParam("size") @DefaultValue("10") int size) {
        return orderService.listMine(currentUser.requireUser().id, status, page, size);
    }

    @GET
    @Path("/{id}")
    public OrderDetailResponse detail(@PathParam("id") Long id) {
        return orderService.detailMine(currentUser.requireUser().id, id);
    }

    @GET
    @Path("/{id}/tracking")
    public OrderTrackingResponse tracking(@PathParam("id") Long id) {
        return orderService.tracking(currentUser.requireUser().id, id);
    }

    @POST
    @Path("/{id}/cancel")
    @Consumes(MediaType.APPLICATION_JSON)
    public OrderDetailResponse cancel(@PathParam("id") Long id, @Valid CancelOrderRequest request) {
        Long userId = currentUser.requireUser().id;
        orderService.cancelMine(userId, id, request);
        return orderService.detailMine(userId, id);
    }

    @POST
    @Path("/{id}/return")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response requestReturn(@PathParam("id") Long id, @Valid CreateReturnRequest request) {
        ReturnResponse response = returnService.create(currentUser.requireUser().id, id, request);
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @GET
    @Path("/{id}/invoice")
    @Produces("application/pdf")
    public Response invoice(@PathParam("id") Long id) {
        OrderService.InvoiceFile file = orderService.invoiceForUser(currentUser.requireUser().id, id);
        return Response.ok(file.content())
                .header("Content-Disposition", "attachment; filename=\"invoice-" + file.orderNumber() + ".pdf\"")
                .type("application/pdf")
                .build();
    }
}
