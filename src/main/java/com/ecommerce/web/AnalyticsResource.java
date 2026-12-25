package com.ecommerce.web;

import com.ecommerce.dto.analytics.AnalyticsDtos.VisitRequest;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.security.RequestInfo;
import com.ecommerce.service.AnalyticsService;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/** Public storefront tracking endpoint (anonymous visitors included). */
@Path("/api/v1/analytics")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class AnalyticsResource {

    @Inject
    AnalyticsService analyticsService;

    @Inject
    CurrentUser currentUser;

    @Inject
    RequestInfo requestInfo;

    @POST
    @Path("/visit")
    public Response recordVisit(@Valid VisitRequest request) {
        analyticsService.recordVisit(currentUser.idOrNull(), requestInfo.clientIp(), requestInfo.userAgent(), request);
        return Response.noContent().build();
    }
}
