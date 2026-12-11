package io.kestra.plugin.scaleway;

import lombok.Getter;

@Getter
public class ScalewayApiException extends RuntimeException {
    private final int statusCode;

    public ScalewayApiException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }
}
