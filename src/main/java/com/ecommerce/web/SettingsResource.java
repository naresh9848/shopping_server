package com.ecommerce.web;

import com.ecommerce.dto.common.StoreSettingsResponse;
import com.ecommerce.service.SettingsService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/v1/settings")
@Produces(MediaType.APPLICATION_JSON)
public class SettingsResource {

    @Inject
    SettingsService settingsService;

    @GET
    @Path("/store")
    public StoreSettingsResponse store() {
        return settingsService.storeSettings();
    }
}
