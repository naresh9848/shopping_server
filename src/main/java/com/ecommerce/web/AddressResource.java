package com.ecommerce.web;

import com.ecommerce.dto.address.AddressDtos.AddressRequest;
import com.ecommerce.dto.address.AddressDtos.AddressResponse;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.service.AddressService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;

@Path("/api/v1/addresses")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"CUSTOMER", "ADMIN", "MANAGER", "DELIVERY_PARTNER"})
public class AddressResource {

    @Inject
    AddressService addressService;

    @Inject
    CurrentUser currentUser;

    @GET
    public List<AddressResponse> list() {
        return addressService.list(currentUser.requireUser().id);
    }

    @POST
    public Response create(@Valid AddressRequest request) {
        AddressResponse response = addressService.create(currentUser.requireUser().id, request);
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @PUT
    @Path("/{id}")
    public AddressResponse update(@PathParam("id") Long id, @Valid AddressRequest request) {
        return addressService.update(currentUser.requireUser().id, id, request);
    }

    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") Long id) {
        addressService.delete(currentUser.requireUser().id, id);
        return Response.noContent().build();
    }

    @PUT
    @Path("/{id}/default")
    public AddressResponse setDefault(@PathParam("id") Long id) {
        return addressService.setDefault(currentUser.requireUser().id, id);
    }
}
