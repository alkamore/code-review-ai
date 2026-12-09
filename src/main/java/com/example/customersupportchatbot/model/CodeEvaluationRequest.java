
package com.example.customersupportchatbot.model;

public record CodeEvaluationRequest(
        String language,
        String code,
        String focus
) {
}
