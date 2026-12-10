
package com.example.customersupportchatbot.service;

import com.example.customersupportchatbot.exception.GeminiApiException;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.codec.DecodingException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;
import java.util.Map;

@Service
public class GeminiAIService {

    private final WebClient webClient;
    private final String model;

    public GeminiAIService(
            @Value("${gemini.api.key}") String apiKey,
            @Value("${gemini.api.base-url:https://generativelanguage.googleapis.com}")
            String baseUrl,
            @Value("${gemini.api.model}") String model) {

        this.model = model;

        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("x-goog-api-key", apiKey)
                .defaultHeader(
                        HttpHeaders.CONTENT_TYPE,
                        MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    // Existing customer-support functionality
    public String generateResponse(String query) {
        String prompt = """
                You are a helpful customer support chatbot.
                Provide a concise and friendly response to this customer query:

                %s
                """.formatted(query);

        return generateContent(prompt);
    }

    // Reusable method for sending any prompt to Gemini
    public String generateContent(String prompt) {

        Map<String, Object> requestBody = Map.of(
                "contents", List.of(
                        Map.of(
                                "role", "user",
                                "parts", List.of(
                                        Map.of("text", prompt)
                                )
                        )
                )
        );

        try {
            JsonNode response = webClient.post()
                    .uri("/v1beta/models/{model}:generateContent", model)
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block();

            JsonNode textNode = response == null
                    ? null
                    : response.path("candidates")
                            .path(0)
                            .path("content")
                            .path("parts")
                            .path(0)
                            .path("text");

            if (textNode == null || textNode.isMissingNode()
                    || textNode.isNull() || textNode.asText().isBlank()) {
                throw new GeminiApiException(
                        HttpStatus.BAD_GATEWAY,
                        "Gemini returned no text response.",
                        null);
            }

            return textNode.asText();

        } catch (WebClientResponseException e) {
            throw new GeminiApiException(
                    HttpStatus.BAD_GATEWAY,
                    "Gemini API request failed with HTTP "
                            + e.getStatusCode().value() + ".",
                    e);
        } catch (WebClientRequestException e) {
            throw new GeminiApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Gemini API is currently unavailable.",
                    e);
        } catch (DecodingException e) {
            throw new GeminiApiException(
                    HttpStatus.BAD_GATEWAY,
                    "Gemini returned an invalid response.",
                    e);
        }
    }
}
