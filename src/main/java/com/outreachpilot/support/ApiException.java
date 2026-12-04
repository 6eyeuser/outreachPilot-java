package com.outreachpilot.support;

/** The standard error shape: {"error": code, "message": text}. */
public class ApiException extends RuntimeException {

    private final String code;
    private final int status;

    public ApiException(String code, String message, int status) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public static ApiException badRequest(String message) {
        return new ApiException("validation", message, 400);
    }

    public static ApiException notFound(String message) {
        return new ApiException("not_found", message, 404);
    }

    public static ApiException conflict(String code, String message) {
        return new ApiException(code, message, 409);
    }

    public String code() {
        return code;
    }

    public int status() {
        return status;
    }
}
