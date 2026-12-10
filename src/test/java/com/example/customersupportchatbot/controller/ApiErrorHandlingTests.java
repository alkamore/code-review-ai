package com.example.customersupportchatbot.controller;

import com.example.customersupportchatbot.exception.ApiExceptionHandler;
import com.example.customersupportchatbot.exception.GeminiApiException;
import com.example.customersupportchatbot.model.ApiErrorResponse;
import com.example.customersupportchatbot.model.ChatRequest;
import com.example.customersupportchatbot.service.GeminiAIService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ApiErrorHandlingTests {

    private final ApiExceptionHandler exceptionHandler =
            new ApiExceptionHandler();

    @Test
    void rejectsBlankChatQueryAsBadRequest() {
        ChatbotController controller =
                new ChatbotController(new GeminiAIService(
                        "test-key",
                        "https://generativelanguage.googleapis.com",
                        "model"));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> controller.chat(new ChatRequest("  ")));

        ResponseEntity<ApiErrorResponse> response =
                exceptionHandler.handleBadRequest(exception);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(
                "Please provide a valid question or message.",
                response.getBody().message());
    }

    @Test
    void returnsBadRequestForMalformedRequestBody() {
        ResponseEntity<ApiErrorResponse> response =
                exceptionHandler.handleUnreadableRequest();

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(
                "Request body is missing or malformed.",
                response.getBody().message());
    }

    @Test
    void mapsGeminiFailureToItsUpstreamHttpStatus() {
        GeminiApiException exception = new GeminiApiException(
                HttpStatus.BAD_GATEWAY,
                "Gemini API request failed.",
                new RuntimeException("upstream failure"));

        ResponseEntity<ApiErrorResponse> response =
                exceptionHandler.handleGeminiFailure(exception);

        assertEquals(HttpStatus.BAD_GATEWAY, response.getStatusCode());
        assertEquals(502, response.getBody().status());
        assertEquals(
                "Gemini API request failed.",
                response.getBody().message());
    }
}
