package com.example.customersupportchatbot.service;

import com.example.customersupportchatbot.exception.GeminiApiException;
import com.example.customersupportchatbot.model.CodeEvaluationRequest;
import com.example.customersupportchatbot.model.CodeEvaluationResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "gemini.api.key=test-key")
@AutoConfigureMockMvc
class ServiceIntegrationTests {

    private static final AtomicReference<MockResponse> MOCK_RESPONSE =
            new AtomicReference<>(new MockResponse(200, "{}"));
    private static final AtomicInteger REQUEST_COUNT = new AtomicInteger();
    private static final HttpServer MOCK_GEMINI_SERVER = startMockServer();

    @Autowired
    private GeminiAIService geminiAIService;

    @Autowired
    private CodeEvaluationService codeEvaluationService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void registerGeminiBaseUrl(DynamicPropertyRegistry registry) {
        registry.add(
                "gemini.api.base-url",
                () -> "http://127.0.0.1:"
                        + MOCK_GEMINI_SERVER.getAddress().getPort());
    }

    @BeforeEach
    void resetMockResponse() {
        MOCK_RESPONSE.set(new MockResponse(200, "{}"));
        REQUEST_COUNT.set(0);
    }

    @AfterAll
    static void stopMockServer() {
        MOCK_GEMINI_SERVER.stop(0);
    }

    @Test
    void geminiServiceReturnsGeneratedText() throws Exception {
        MOCK_RESPONSE.set(new MockResponse(
                200,
                geminiResponseWithText("Test response")));

        assertEquals(
                "Test response",
                geminiAIService.generateContent("Test prompt"));
        assertEquals(1, REQUEST_COUNT.get());
    }

    @Test
    void geminiServiceMapsUpstreamFailureToBadGateway() {
        MOCK_RESPONSE.set(new MockResponse(500, "{}"));

        GeminiApiException exception = assertThrows(
                GeminiApiException.class,
                () -> geminiAIService.generateContent("Test prompt"));

        assertEquals(502, exception.getStatus().value());
    }

    @Test
    void geminiServiceMapsMalformedUpstreamJsonToBadGateway() {
        MOCK_RESPONSE.set(new MockResponse(200, "{not-json"));

        GeminiApiException exception = assertThrows(
                GeminiApiException.class,
                () -> geminiAIService.generateContent("Test prompt"));

        assertEquals(502, exception.getStatus().value());
    }

    @Test
    void codeEvaluationServiceParsesGeminiEvaluation() throws Exception {
        CodeEvaluationResponse expected = new CodeEvaluationResponse(
                90,
                85,
                80,
                95,
                "Good implementation",
                List.of("One issue"),
                List.of("One suggestion"),
                "return true;",
                "O(1)",
                "O(1)");
        String evaluationJson = objectMapper.writeValueAsString(expected);
        MOCK_RESPONSE.set(new MockResponse(
                200,
                geminiResponseWithText(evaluationJson)));

        CodeEvaluationResponse actual = codeEvaluationService.evaluateCode(
                new CodeEvaluationRequest(
                        "Java",
                        "return true;",
                        "Correctness"));

        assertEquals(expected, actual);
        assertEquals(1, REQUEST_COUNT.get());
    }

    @Test
    void codeEvaluationServiceRejectsEmptyCodeWithoutCallingGemini() {
        assertThrows(
                IllegalArgumentException.class,
                () -> codeEvaluationService.evaluateCode(
                        new CodeEvaluationRequest("Java", "  ", null)));

        assertEquals(0, REQUEST_COUNT.get());
    }

    @Test
    void codeEvaluationServiceMapsMalformedGeminiJsonToBadGateway()
            throws Exception {
        MOCK_RESPONSE.set(new MockResponse(
                200,
                geminiResponseWithText("not valid JSON")));

        GeminiApiException exception = assertThrows(
                GeminiApiException.class,
                () -> codeEvaluationService.evaluateCode(
                        new CodeEvaluationRequest(
                                "Java",
                                "return true;",
                                null)));

        assertEquals(502, exception.getStatus().value());
    }

    @Test
    void codeEvaluationServiceRejectsMissingFieldsFromGemini()
            throws Exception {
        MOCK_RESPONSE.set(new MockResponse(
                200,
                geminiResponseWithText("{\"correctnessScore\":90}")));

        GeminiApiException exception = assertThrows(
                GeminiApiException.class,
                () -> codeEvaluationService.evaluateCode(
                        new CodeEvaluationRequest(
                                "Java",
                                "return true;",
                                null)));

        assertEquals(502, exception.getStatus().value());
    }

    @Test
    void codeEvaluationServiceRejectsScoresOutsideValidRange()
            throws Exception {
        CodeEvaluationResponse invalidEvaluation =
                new CodeEvaluationResponse(
                        101,
                        85,
                        80,
                        95,
                        "Good implementation",
                        List.of(),
                        List.of(),
                        "return true;",
                        "O(1)",
                        "O(1)");
        MOCK_RESPONSE.set(new MockResponse(
                200,
                geminiResponseWithText(
                        objectMapper.writeValueAsString(invalidEvaluation))));

        GeminiApiException exception = assertThrows(
                GeminiApiException.class,
                () -> codeEvaluationService.evaluateCode(
                        new CodeEvaluationRequest(
                                "Java",
                                "return true;",
                                null)));

        assertEquals(502, exception.getStatus().value());
    }

    @Test
    void unknownRouteReturnsNotFound() throws Exception {
        mockMvc.perform(get("/not-a-route"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void unsupportedMethodReturnsMethodNotAllowed() throws Exception {
        mockMvc.perform(get("/api/code/evaluate"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }

    @Test
    void unsupportedRequestMediaTypeReturns415() throws Exception {
        mockMvc.perform(post("/api/code/evaluate")
                        .contentType("text/plain")
                        .content("not-json"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.status").value(415));
    }

    private String geminiResponseWithText(String text)
            throws JsonProcessingException {
        return objectMapper.writeValueAsString(Map.of(
                "candidates",
                List.of(Map.of(
                        "content",
                        Map.of(
                                "parts",
                                List.of(Map.of("text", text)))))));
    }

    private static HttpServer startMockServer() {
        try {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress("127.0.0.1", 0),
                    0);
            server.createContext(
                    "/v1beta/models/",
                    ServiceIntegrationTests::writeMockResponse);
            server.start();
            return server;
        } catch (IOException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static void writeMockResponse(HttpExchange exchange)
            throws IOException {
        REQUEST_COUNT.incrementAndGet();
        MockResponse response = MOCK_RESPONSE.get();
        byte[] responseBody =
                response.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set(
                "Content-Type",
                "application/json");
        exchange.sendResponseHeaders(
                response.status(),
                responseBody.length);
        try (var output = exchange.getResponseBody()) {
            output.write(responseBody);
        }
    }

    private record MockResponse(int status, String body) {
    }
}
