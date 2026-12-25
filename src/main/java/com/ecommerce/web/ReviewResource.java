package com.ecommerce.web;

import com.ecommerce.dto.review.ReviewDtos.HelpfulResponse;
import com.ecommerce.dto.review.ReviewDtos.ReviewRequest;
import com.ecommerce.dto.review.ReviewDtos.ReviewResponse;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.service.ReviewService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api/v1/reviews")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class ReviewResource {

    @Inject
    ReviewService reviewService;

    @Inject
    CurrentUser currentUser;

    @PUT
    @Path("/{id}")
    public ReviewResponse update(@PathParam("id") Long id, @Valid ReviewRequest request) {
        return reviewService.update(currentUser.requireUser().id, id, request);
    }

    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") Long id) {
        reviewService.deleteOwn(currentUser.requireUser().id, id);
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/helpful")
    public HelpfulResponse toggleHelpful(@PathParam("id") Long id) {
        return reviewService.toggleHelpful(currentUser.requireUser().id, id);
    }
}
