package com.ecommerce.web;

import com.ecommerce.dto.common.UploadResponse;
import com.ecommerce.exception.ApiException;
import com.ecommerce.service.UploadService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import java.nio.file.Files;

@Path("/api/v1/uploads")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"ADMIN", "MANAGER"})
public class UploadResource {

    @jakarta.inject.Inject
    UploadService uploadService;

    @POST
    @Path("/images")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public UploadResponse uploadImage(@RestForm("file") FileUpload file, @RestForm("filename") String filename) {
        if (file == null) {
            throw ApiException.badRequest("FILE_REQUIRED", "Please select an image to upload");
        }
        try {
            byte[] bytes = Files.readAllBytes(file.uploadedFile());
            String name = filename != null && !filename.isBlank() ? filename : file.fileName();
            return uploadService.uploadImage(bytes, name, file.contentType());
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.badRequest("UPLOAD_READ_FAILED", "Could not read the uploaded file");
        }
    }
}
