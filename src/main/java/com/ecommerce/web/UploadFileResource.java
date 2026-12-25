package com.ecommerce.web;

import com.ecommerce.service.UploadService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.CacheControl;
import jakarta.ws.rs.core.Response;

import java.nio.file.Files;
import java.time.Duration;

/** Serves locally-stored uploads from {@code app.upload-dir} (Cloudinary URLs bypass this endpoint). */
@Path("/uploads")
public class UploadFileResource {

    @Inject
    UploadService uploadService;

    @GET
    @Path("/{filename}")
    public Response serve(@PathParam("filename") String filename) {
        java.nio.file.Path file = uploadService.resolveLocalFile(filename);
        try {
            byte[] bytes = Files.readAllBytes(file);
            CacheControl cache = new CacheControl();
            cache.setMaxAge((int) Duration.ofDays(30).toSeconds());
            cache.setPrivate(false);
            return Response.ok(bytes)
                    .type(UploadService.detectContentType(filename))
                    .cacheControl(cache)
                    .header("X-Content-Type-Options", "nosniff")
                    .build();
        } catch (Exception e) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
    }
}
