package com.brsvs.mirage.core;

public class MockException extends RuntimeException {
    private final String code;
    public MockException(String code, String message) { super(message); this.code = code; }
    public String getCode() { return code; }
}
