
package com.example.customersupportchatbot.controller;

import com.example.customersupportchatbot.model.CodeEvaluationRequest;
import com.example.customersupportchatbot.model.CodeEvaluationResponse;
import com.example.customersupportchatbot.service.CodeEvaluationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/code")
public class CodeEvaluationController {

    private final CodeEvaluationService codeEvaluationService;

    public CodeEvaluationController(
            CodeEvaluationService codeEvaluationService) {
        this.codeEvaluationService = codeEvaluationService;
    }

    @PostMapping("/evaluate")
    public ResponseEntity<CodeEvaluationResponse> evaluateCode(
            @RequestBody CodeEvaluationRequest request) {

        CodeEvaluationResponse response =
                codeEvaluationService.evaluateCode(request);

        return ResponseEntity.ok(response);
    }
}
