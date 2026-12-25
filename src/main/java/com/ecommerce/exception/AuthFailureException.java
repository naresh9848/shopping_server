package com.ecommerce.exception;

/** Auth failure that must NOT roll back transactional side effects (failed-attempt counters, family revocation). */
public class AuthFailureException extends ApiException {

    public AuthFailureException(int status, String code, String message) {
        super(status, code, message);
    }
}
