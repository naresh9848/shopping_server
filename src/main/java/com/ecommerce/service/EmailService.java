package com.ecommerce.service;

import com.ecommerce.config.AppProperties;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.ReturnRequest;
import com.ecommerce.entity.Shipment;
import com.ecommerce.entity.User;
import com.ecommerce.util.HtmlEscaper;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.Mailer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Sends transactional emails. Mail failures are logged and never break the business flow. */
@ApplicationScoped
public class EmailService {

    private static final Logger LOG = Logger.getLogger(EmailService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy").withZone(ZoneId.of("Asia/Kolkata"));

    @Inject
    Mailer mailer;

    @Inject
    AppProperties properties;

    public void sendVerificationEmail(User user, String rawToken) {
        String link = properties.frontendUrl() + "/verify-email?token=" + rawToken;
        String body = """
                <p>Hi %s,</p>
                <p>Welcome to VV Boutique! Please verify your email address to secure your account.</p>
                <p><a href="%s" style="display:inline-block;padding:10px 18px;background:#2563eb;color:#fff;border-radius:6px;text-decoration:none">Verify email</a></p>
                <p>This link expires in %d hours. If the button does not work, copy this URL into your browser:<br>%s</p>
                """.formatted(HtmlEscaper.escape(user.fullName), link, properties.security().verificationTokenTtlHours(), link);
        send(user.email, "Verify your VV Boutique email", wrap("Verify your email", body), true);
    }

    public void sendPasswordResetEmail(User user, String rawToken) {
        String link = properties.frontendUrl() + "/reset-password?token=" + rawToken;
        String body = """
                <p>Hi %s,</p>
                <p>We received a request to reset your VV Boutique password. This link is valid for %d minutes.</p>
                <p><a href="%s" style="display:inline-block;padding:10px 18px;background:#2563eb;color:#fff;border-radius:6px;text-decoration:none">Reset password</a></p>
                <p>If you did not request this, you can safely ignore this email.</p>
                """.formatted(HtmlEscaper.escape(user.fullName), properties.security().resetTokenTtlMinutes(), link);
        send(user.email, "Reset your VV Boutique password", wrap("Reset your password", body), true);
    }

    public void sendPasswordChangedEmail(User user) {
        String body = "<p>Hi %s,</p><p>Your VV Boutique password was changed and all other sessions were signed out. If this wasn't you, contact support immediately.</p>"
                .formatted(HtmlEscaper.escape(user.fullName));
        send(user.email, "Your VV Boutique password was changed", wrap("Password changed", body), false);
    }

    public void sendOrderConfirmation(Order order) {
        User user = order.user;
        String body = """
                <p>Hi %s,</p>
                <p>Thank you for your order <strong>%s</strong> placed on %s.</p>
                <p>Order total: <strong>%s %s</strong> (%s)</p>
                <p><a href="%s/orders/%d" style="display:inline-block;padding:10px 18px;background:#2563eb;color:#fff;border-radius:6px;text-decoration:none">View order</a></p>
                """.formatted(HtmlEscaper.escape(user.fullName), order.orderNumber, DATE_FMT.format(order.placedAt),
                order.currency, order.grandTotal.toPlainString(), order.paymentMethod.name(),
                properties.frontendUrl(), order.id);
        send(user.email, "Order " + order.orderNumber + " confirmed", wrap("Order confirmation", body), true);
    }

    public void sendPaymentReceipt(Order order, BigDecimal amount) {
        User user = order.user;
        String body = """
                <p>Hi %s,</p>
                <p>We received your payment of <strong>%s %s</strong> for order <strong>%s</strong>.</p>
                <p><a href="%s/orders/%d" style="display:inline-block;padding:10px 18px;background:#2563eb;color:#fff;border-radius:6px;text-decoration:none">View order</a></p>
                """.formatted(HtmlEscaper.escape(user.fullName), order.currency, amount.toPlainString(), order.orderNumber,
                properties.frontendUrl(), order.id);
        send(user.email, "Payment received for order " + order.orderNumber, wrap("Payment receipt", body), true);
    }

    public void sendShipmentUpdate(Order order, Shipment shipment, String statusLabel) {
        User user = order.user;
        String tracking = shipment.trackingNumber == null ? "—" : shipment.trackingNumber;
        String body = """
                <p>Hi %s,</p>
                <p>Your order <strong>%s</strong> is now <strong>%s</strong>.</p>
                <p>Carrier: %s<br>Tracking number: %s</p>
                <p><a href="%s/orders/%d/tracking" style="display:inline-block;padding:10px 18px;background:#2563eb;color:#fff;border-radius:6px;text-decoration:none">Track order</a></p>
                """.formatted(HtmlEscaper.escape(user.fullName), order.orderNumber, HtmlEscaper.escape(statusLabel),
                HtmlEscaper.escape(shipment.carrier == null ? "VV Boutique Logistics" : shipment.carrier), HtmlEscaper.escape(tracking),
                properties.frontendUrl(), order.id);
        send(user.email, "Order " + order.orderNumber + " update: " + statusLabel, wrap("Delivery update", body), false);
    }

    public void sendOrderCancelled(Order order) {
        String body = """
                <p>Hi %s,</p>
                <p>Your order <strong>%s</strong> has been cancelled. %s</p>
                """.formatted(HtmlEscaper.escape(order.user.fullName), order.orderNumber,
                order.cancelReason == null ? "" : "Reason: " + HtmlEscaper.escape(order.cancelReason));
        send(order.user.email, "Order " + order.orderNumber + " cancelled", wrap("Order cancelled", body), true);
    }

    public void sendReturnUpdate(ReturnRequest request, String statusLabel, String notes) {
        String body = """
                <p>Hi %s,</p>
                <p>Your return request <strong>%s</strong> for order <strong>%s</strong> is now <strong>%s</strong>.</p>
                %s
                """.formatted(HtmlEscaper.escape(request.user.fullName), request.returnNumber, request.order.orderNumber,
                HtmlEscaper.escape(statusLabel), notes == null ? "" : "<p>" + HtmlEscaper.escape(notes) + "</p>");
        send(request.user.email, "Return " + request.returnNumber + " update", wrap("Return update", body), true);
    }

    public void sendRefundConfirmation(Order order, BigDecimal amount) {
        String body = """
                <p>Hi %s,</p>
                <p>A refund of <strong>%s %s</strong> for order <strong>%s</strong> has been processed to your original payment method.</p>
                """.formatted(HtmlEscaper.escape(order.user.fullName), order.currency, amount.toPlainString(), order.orderNumber);
        send(order.user.email, "Refund processed for order " + order.orderNumber, wrap("Refund processed", body), true);
    }

    private void send(String to, String subject, String html, boolean includeFooter) {
        try {
            Mail mail = Mail.withHtml(to, subject, html);
            mailer.send(mail);
        } catch (Exception e) {
            LOG.warnf(e, "Failed to send email '%s' to %s", subject, to);
        }
    }

    private String wrap(String heading, String body) {
        return """
                <!DOCTYPE html><html><body style="font-family:Arial,Helvetica,sans-serif;color:#1f2937;background:#f8fafc;padding:24px">
                <div style="max-width:560px;margin:0 auto;background:#fff;border-radius:10px;padding:28px;border:1px solid #e5e7eb">
                <h2 style="margin-top:0;color:#111827">%s</h2>
                %s
                <hr style="border:none;border-top:1px solid #e5e7eb;margin:24px 0">
                <p style="font-size:12px;color:#6b7280">VV Boutique &middot; This is an automated message, please do not reply.</p>
                </div></body></html>
                """.formatted(HtmlEscaper.escape(heading), body);
    }
}
