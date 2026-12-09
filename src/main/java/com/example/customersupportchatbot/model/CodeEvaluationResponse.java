
package com.example.customersupportchatbot.model;

import java.util.List;

public record CodeEvaluationResponse(
        int correctnessScore,
        int codeQualityScore,
        int performanceScore,
        int securityScore,
        String overallAssessment,
        List<String> issues,
        List<String> suggestions,
        String correctedCode,
        String timeComplexity,
        String spaceComplexity
) {
}
