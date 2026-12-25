package com.ecommerce.web;

import com.ecommerce.dto.payment.PaymentDtos.CreatePaymentRequest;
import com.ecommerce.dto.payment.PaymentDtos.PaymentFailureRequest;
import com.ecommerce.dto.payment.PaymentDtos.PaymentInitResponse;
import com.ecommerce.dto.payment.PaymentDtos.PaymentResultResponse;
import com.ecommerce.dto.payment.PaymentDtos.VerifyPaymentRequest;
import com.ecommerce.dto.review.ReviewDtos.ReviewResponse;
import com.ecommerce.entity.Payment;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.service.PaymentService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.Map;

@Path("/api/v1/payments")
@Produces(MediaType.APPLICATION_JSON)
public class PaymentResource {

    @Inject
    PaymentService paymentService;

    @Inject
    CurrentUser currentUser;

    @Inject
    OrderMapper orderMapper;

    @POST
    @Path("/create")
    @Consumes(MediaType.APPLICATION_JSON)
    @Authenticated
    public PaymentInitResponse create(@Valid CreatePaymentRequest request) {
        return paymentService.initiate(currentUser.requireUser().id, request.orderId());
    }

    @POST
    @Path("/verify")
    @Consumes(MediaType.APPLICATION_JSON)
    @Authenticated
    public PaymentResultResponse verify(@Valid VerifyPaymentRequest request) {
        return paymentService.verify(currentUser.requireUser().id, request);
    }

    @POST
    @Path("/failed")
    @Consumes(MediaType.APPLICATION_JSON)
    @Authenticated
    public PaymentResultResponse failed(@Valid PaymentFailureRequest request) {
        return paymentService.failed(currentUser.requireUser().id, request);
    }

    @POST
    @Path("/webhook")
    @Consumes(MediaType.WILDCARD)
    public Map<String, String> webhook(String rawBody,
                                       @HeaderParam("X-Razorpay-Signature") String signature,
                                       @HeaderParam("X-Razorpay-Event-Id") String eventId) {
        String outcome = paymentService.handleWebhook(rawBody == null ? "" : rawBody, signature, eventId);
        return Map.of("status", "ok", "outcome", outcome);
    }
}
