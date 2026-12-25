package com.ecommerce.web;

import com.ecommerce.dto.common.MessageResponse;
import com.ecommerce.dto.user.UserDtos.NotificationResponse;
import com.ecommerce.dto.user.UserDtos.UnreadCountResponse;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.service.NotificationService;
import com.ecommerce.util.PageResponse;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

@Path("/api/v1/notifications")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"CUSTOMER", "ADMIN", "MANAGER", "DELIVERY_PARTNER"})
public class NotificationResource {

    @Inject
    NotificationService notificationService;

    @Inject
    CurrentUser currentUser;

    @GET
    public PageResponse<NotificationResponse> list(@QueryParam("page") @DefaultValue("0") int page,
                                                   @QueryParam("size") @DefaultValue("20") int size,
                                                   @QueryParam("unreadOnly") @DefaultValue("false") boolean unreadOnly) {
        return notificationService.list(currentUser.requireUser().id, page, size, unreadOnly);
    }

    @GET
    @Path("/unread-count")
    public UnreadCountResponse unreadCount() {
        return new UnreadCountResponse(notificationService.unreadCount(currentUser.requireUser().id));
    }

    @PUT
    @Path("/{id}/read")
    public MessageResponse markRead(@PathParam("id") Long id) {
        notificationService.markRead(currentUser.requireUser().id, id);
        return new MessageResponse("Notification marked as read");
    }

    @PUT
    @Path("/read-all")
    public MessageResponse markAllRead() {
        int count = notificationService.markAllRead(currentUser.requireUser().id);
        return new MessageResponse(count + " notification(s) marked as read");
    }

    @DELETE
    @Path("/{id}")
    public MessageResponse delete(@PathParam("id") Long id) {
        notificationService.delete(currentUser.requireUser().id, id);
        return new MessageResponse("Notification deleted");
    }
}
