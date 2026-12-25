package com.ecommerce.exception;

import com.fasterxml.jackson.core.JsonProcessingException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/** Maps malformed JSON payloads to HTTP 400 without leaking parser internals. */
@Provider
public class JsonExceptionMapper implements ExceptionMapper<JsonProcessingException> {

    @Context
    UriInfo uriInfo;

    @Override
    public Response toResponse(JsonProcessingException exception) {
        String path = uriInfo != null ? uriInfo.getRequestUri().getPath() : null;
        return ErrorResponses.build(400, "Bad Request", "MALFORMED_JSON",
                "The request body contains malformed JSON or an invalid value", path);
    }
}
