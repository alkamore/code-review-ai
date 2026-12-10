package com.example.customersupportchatbot.model;

public record ApiErrorResponse(
        int status,
        String error,
        String message
) {
}
