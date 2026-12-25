package com.ecommerce.service;

import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import jakarta.enterprise.context.ApplicationScoped;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Generates a clean one-page (per 22 items) PDF invoice for an order using PDFBox. */
@ApplicationScoped
public class InvoicePdfService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(ZoneId.of("Asia/Kolkata"));
    private static final float MARGIN = 50f;
    private static final float PAGE_W = PDRectangle.A4.getWidth();
    private static final float PAGE_H = PDRectangle.A4.getHeight();

    public byte[] generate(Order order) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDFont regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDFont bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            int itemsPerPage = 22;
            int itemCount = order.items.size();
            int pages = Math.max(1, (int) Math.ceil(itemCount / (double) itemsPerPage));
            int index = 0;
            for (int p = 0; p < pages; p++) {
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                    float y = PAGE_H - MARGIN;
                    y = write(cs, bold, 22, MARGIN, y, "VV Boutique");
                    y -= 4;
                    y = write(cs, regular, 9, MARGIN, y, "Tax Invoice / Order Summary");
                    y -= 10;
                    y = write(cs, bold, 14, MARGIN, y, "Invoice for Order " + order.orderNumber);
                    y -= 6;
                    y = write(cs, regular, 10, MARGIN, y, "Placed on: " + DATE_FMT.format(order.placedAt));
                    y = write(cs, regular, 10, MARGIN, y, "Order status: " + order.status + "   |   Payment: " + order.paymentMethod + " (" + order.paymentStatus + ")");
                    y -= 6;

                    // Billing / shipping blocks
                    float col2 = MARGIN + 280;
                    float top = y;
                    write(cs, bold, 10, MARGIN, y, "Shipping address");
                    y -= 14;
                    y = write(cs, regular, 9.5f, MARGIN, y, order.shipFullName);
                    y = write(cs, regular, 9.5f, MARGIN, y, order.shipLine1);
                    if (order.shipLine2 != null && !order.shipLine2.isBlank()) {
                        y = write(cs, regular, 9.5f, MARGIN, y, order.shipLine2);
                    }
                    y = write(cs, regular, 9.5f, MARGIN, y, order.shipCity + ", " + order.shipState + " " + order.shipPostalCode);
                    y = write(cs, regular, 9.5f, MARGIN, y, order.shipCountry + "  |  Phone: " + order.shipPhone);

                    float y2 = top;
                    y2 = write(cs, bold, 10, col2, y2 - 12, "Customer");
                    y2 = write(cs, regular, 9.5f, col2, y2 - 12, order.user.fullName);
                    y2 = write(cs, regular, 9.5f, col2, y2 - 12, order.user.email);
                    y2 = write(cs, bold, 10, col2, y2 - 12, "Shipping method");
                    y2 = write(cs, regular, 9.5f, col2, y2 - 12, safe(order.shippingMethodName));
                    y2 = write(cs, regular, 9.5f, col2, y2 - 12, "Est. delivery: " + (order.estimatedDeliveryDate == null ? "-" : order.estimatedDeliveryDate.toString()));

                    y = Math.min(y, y2) - 18;

                    // Table header
                    cs.setNonStrokingColor(37 / 255f, 99 / 255f, 235 / 255f);
                    cs.addRect(MARGIN, y - 4, PAGE_W - 2 * MARGIN, 18);
                    cs.fill();
                    cs.setNonStrokingColor(255 / 255f, 255 / 255f, 255 / 255f);
                    writeAt(cs, bold, 9, MARGIN + 4, y, "Item");
                    writeAt(cs, bold, 9, MARGIN + 290, y, "Qty");
                    writeAt(cs, bold, 9, MARGIN + 325, y, "Unit price");
                    writeAt(cs, bold, 9, MARGIN + 395, y, "Tax");
                    writeAt(cs, bold, 9, MARGIN + 445, y, "Line total");
                    cs.setNonStrokingColor(17 / 255f, 24 / 255f, 39 / 255f);
                    y -= 26;

                    int end = Math.min(itemCount, index + itemsPerPage);
                    for (; index < end; index++) {
                        OrderItem item = order.items.get(index);
                        String variant = (item.size != null ? " (" + item.size : "") + (item.color != null ? (item.size != null ? ", " : " (") + item.color : "") + ((item.size != null || item.color != null) ? ")" : "");
                        writeAt(cs, regular, 9, MARGIN + 4, y, truncate(item.productName + variant, 52));
                        writeAt(cs, regular, 9, MARGIN + 294, y, String.valueOf(item.quantity));
                        writeAt(cs, regular, 9, MARGIN + 325, y, money(item.unitPrice));
                        writeAt(cs, regular, 9, MARGIN + 395, y, money(item.taxAmount));
                        writeAt(cs, regular, 9, MARGIN + 445, y, money(item.lineTotal));
                        y -= 6;
                        cs.setStrokingColor(229 / 255f, 231 / 255f, 235 / 255f);
                        cs.setLineWidth(0.5f);
                        cs.moveTo(MARGIN, y);
                        cs.lineTo(PAGE_W - MARGIN, y);
                        cs.stroke();
                        cs.setNonStrokingColor(17 / 255f, 24 / 255f, 39 / 255f);
                        y -= 14;
                    }

                    if (p == pages - 1) {
                        y -= 10;
                        float labelX = PAGE_W - MARGIN - 190;
                        float valueX = PAGE_W - MARGIN - 60;
                        y = summaryRow(cs, regular, 10, labelX, valueX, y, "Subtotal (MRP)", money(order.subtotal));
                        y = summaryRow(cs, regular, 10, labelX, valueX, y, "Product discount", "- " + money(order.productDiscount));
                        if (order.couponDiscount != null && order.couponDiscount.signum() > 0) {
                            y = summaryRow(cs, regular, 10, labelX, valueX, y, "Coupon" + (order.couponCode != null ? " (" + order.couponCode + ")" : ""), "- " + money(order.couponDiscount));
                        }
                        y = summaryRow(cs, regular, 10, labelX, valueX, y, "Tax", money(order.taxAmount));
                        y = summaryRow(cs, regular, 10, labelX, valueX, y, "Shipping", money(order.shippingAmount));
                        cs.setStrokingColor(17 / 255f, 24 / 255f, 39 / 255f);
                        cs.setLineWidth(0.8f);
                        cs.moveTo(labelX, y + 3);
                        cs.lineTo(PAGE_W - MARGIN, y + 3);
                        cs.stroke();
                        y -= 10;
                        summaryRow(cs, bold, 12, labelX, valueX, y, "Grand total", order.currency + " " + money(order.grandTotal));
                        cs.setNonStrokingColor(17 / 255f, 24 / 255f, 39 / 255f);
                    } else {
                        y -= 12;
                        write(cs, regular, 9, MARGIN, y, "Continued on next page...");
                    }

                    write(cs, regular, 8, MARGIN, 42, "This is a computer-generated invoice from VV Boutique and does not require a signature.");
                }
            }
            document.save(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate invoice PDF", e);
        }
    }

    private float summaryRow(PDPageContentStream cs, PDFont font, float size, float labelX, float valueX, float y, String label, String value) throws Exception {
        writeAt(cs, font, size, labelX, y, label);
        writeAt(cs, font, size, valueX, y, value);
        return y - 16;
    }

    private float write(PDPageContentStream cs, PDFont font, float size, float x, float y, String text) throws Exception {
        writeAt(cs, font, size, x, y, text);
        return y - (size + 5);
    }

    private void writeAt(PDPageContentStream cs, PDFont font, float size, float x, float y, String text) throws Exception {
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(sanitize(text));
        cs.endText();
    }

    private static String sanitize(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (c == '\u20B9') {
                sb.append("Rs.");
            } else if (c >= 32 && c <= 126) {
                sb.append(c);
            } else if (c == '\n' || c == '\t') {
                sb.append(' ');
            } else {
                sb.append('?');
            }
        }
        return sb.toString();
    }

    private static String truncate(String value, int max) {
        String safe = sanitize(value);
        return safe.length() > max ? safe.substring(0, max - 3) + "..." : safe;
    }

    private static String money(BigDecimal value) {
        return value == null ? "0.00" : value.toPlainString();
    }

    private static String safe(String value) {
        return value == null ? "-" : value;
    }
}
