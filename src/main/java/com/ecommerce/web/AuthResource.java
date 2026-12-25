package com.ecommerce.web;

import com.ecommerce.dto.auth.AuthDtos.AuthResponse;
import com.ecommerce.dto.auth.AuthDtos.ForgotPasswordRequest;
import com.ecommerce.dto.auth.AuthDtos.LoginRequest;
import com.ecommerce.dto.auth.AuthDtos.LogoutRequest;
import com.ecommerce.dto.auth.AuthDtos.RefreshRequest;
import com.ecommerce.dto.auth.AuthDtos.RegisterRequest;
import com.ecommerce.dto.auth.AuthDtos.ResetPasswordRequest;
import com.ecommerce.dto.auth.AuthDtos.VerifyEmailRequest;
import com.ecommerce.dto.common.MessageResponse;
import com.ecommerce.security.RequestInfo;
import com.ecommerce.service.AuthService;
import com.ecommerce.service.CartService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api/v1/auth")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class AuthResource {

    @Inject
    AuthService authService;

    @Inject
    CartService cartService;

    @Inject
    RequestInfo requestInfo;

    @POST
    @Path("/register")
    public Response register(@Valid RegisterRequest request, @HeaderParam("X-Guest-Token") String guestToken) {
        AuthResponse response = authService.register(request, requestInfo.clientIp(), requestInfo.userAgent());
        mergeGuestCart(response, guestToken);
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @POST
    @Path("/login")
    public AuthResponse login(@Valid LoginRequest request, @HeaderParam("X-Guest-Token") String guestToken) {
        AuthResponse response = authService.login(request, requestInfo.clientIp(), requestInfo.userAgent());
        mergeGuestCart(response, guestToken);
        return response;
    }

    @POST
    @Path("/refresh")
    public AuthResponse refresh(@Valid RefreshRequest request) {
        return authService.refresh(request.refreshToken(), requestInfo.clientIp(), requestInfo.userAgent());
    }

    @POST
    @Path("/logout")
    @Authenticated
    public MessageResponse logout(LogoutRequest request) {
        authService.logout(request == null ? new LogoutRequest(null, false) : request);
        return new MessageResponse("You have been signed out");
    }

    @POST
    @Path("/forgot-password")
    public MessageResponse forgotPassword(@Valid ForgotPasswordRequest request) {
        authService.forgotPassword(request);
        return new MessageResponse("If an account exists for that email, we have sent password reset instructions");
    }

    @POST
    @Path("/reset-password")
    public MessageResponse resetPassword(@Valid ResetPasswordRequest request) {
        authService.resetPassword(request);
        return new MessageResponse("Your password has been reset. Please sign in with your new password.");
    }

    @POST
    @Path("/verify-email")
    public MessageResponse verifyEmail(@Valid VerifyEmailRequest request) {
        authService.verifyEmail(request);
        return new MessageResponse("Your email address has been verified");
    }

    @POST
    @Path("/resend-verification")
    @Authenticated
    public MessageResponse resendVerification() {
        authService.resendVerification();
        return new MessageResponse("If your email is not verified yet, a new verification link has been sent");
    }

    private void mergeGuestCart(AuthResponse response, String guestToken) {
        if (guestToken != null && !guestToken.isBlank()) {
            cartService.mergeGuestCart(response.user().id(), guestToken.trim());
        }
    }
}
