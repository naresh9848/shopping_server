package com.ecommerce.util;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** Generates human-readable, unique-enough business references (order, return, shipment numbers). */
public final class ReferenceGenerator {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private ReferenceGenerator() {
    }

    public static String orderNumber() {
        return reference("ORD");
    }

    public static String returnNumber() {
        return reference("RET");
    }

    public static String shipmentNumber() {
        return reference("SHP");
    }

    public static String trackingNumber() {
        return reference("TRK");
    }

    private static String reference(String prefix) {
        StringBuilder sb = new StringBuilder(prefix).append('-').append(LocalDate.now().format(DATE)).append('-');
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 6; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
