package com.wesleyey.toEvent.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.FORBIDDEN)
public class PremiumFeatureRequiredException extends RuntimeException {
    public PremiumFeatureRequiredException(String message) {
        super(message);
    }
}
