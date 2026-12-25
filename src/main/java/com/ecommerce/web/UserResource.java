package com.ecommerce.web;

import com.ecommerce.dto.common.MessageResponse;
import com.ecommerce.dto.user.UserDtos.ChangePasswordRequest;
import com.ecommerce.dto.user.UserDtos.NotificationPreferencesRequest;
import com.ecommerce.dto.user.UserDtos.UpdateProfileRequest;
import com.ecommerce.dto.user.UserDtos.UserResponse;
import com.ecommerce.exception.ApiException;
import com.ecommerce.service.UserService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/v1/users")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"CUSTOMER", "ADMIN", "MANAGER", "DELIVERY_PARTNER"})
public class UserResource {

    @Inject
    UserService userService;

    public record AvatarRequest(@NotBlank(message = "Image URL is required") @Size(max = 1000, message = "Image URL is too long") String imageUrl) {
    }

    @GET
    @Path("/me")
    public UserResponse me() {
        return userService.me();
    }

    @PUT
    @Path("/me")
    public UserResponse updateProfile(@Valid UpdateProfileRequest request) {
        return userService.updateProfile(request);
    }

    @PUT
    @Path("/me/password")
    public MessageResponse changePassword(@Valid ChangePasswordRequest request) {
        userService.changePassword(request);
        return new MessageResponse("Password updated successfully");
    }

    @PUT
    @Path("/me/notification-preferences")
    public UserResponse updateNotificationPreferences(NotificationPreferencesRequest request) {
        if (request == null) {
            throw ApiException.badRequest("INVALID_REQUEST", "Notification preferences are required");
        }
        return userService.updateNotificationPreferences(request);
    }

    @PUT
    @Path("/me/avatar")
    public UserResponse updateAvatar(@Valid AvatarRequest request) {
        return userService.updateAvatar(request.imageUrl().trim());
    }
}
