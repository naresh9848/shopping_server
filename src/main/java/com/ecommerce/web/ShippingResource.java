package com.ecommerce.web;

import com.ecommerce.dto.checkout.CheckoutDtos.ShippingMethodOption;
import com.ecommerce.service.ShippingService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.math.BigDecimal;
import java.util.List;

@Path("/api/v1/shipping-methods")
@Produces(MediaType.APPLICATION_JSON)
public class ShippingResource {

    @Inject
    ShippingService shippingService;

    @GET
    public List<ShippingMethodOption> list(@QueryParam("taxableAmount") BigDecimal taxableAmount) {
        return shippingService.activeOptions(taxableAmount);
    }
}
