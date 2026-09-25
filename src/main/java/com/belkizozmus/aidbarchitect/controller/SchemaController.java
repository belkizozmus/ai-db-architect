package com.belkizozmus.aidbarchitect.controller;

import com.belkizozmus.aidbarchitect.dto.AnalysisResponseDto;
import com.belkizozmus.aidbarchitect.dto.SchemaRequestDto;
import com.belkizozmus.aidbarchitect.dto.SchemaResponseDto;
import com.belkizozmus.aidbarchitect.entity.SavedSchema;
import com.belkizozmus.aidbarchitect.service.FileExtractionService;
import com.belkizozmus.aidbarchitect.service.GeminiService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import com.belkizozmus.aidbarchitect.dto.ChatRequestDto;
import com.belkizozmus.aidbarchitect.dto.ChatResponseDto;

import java.util.List;

@RestController
@RequestMapping("/api/v1/schema")
@RequiredArgsConstructor
public class SchemaController {

    private final GeminiService geminiService;
    private final FileExtractionService fileExtractionService; 

    @PostMapping("/analyze")
    public ResponseEntity<AnalysisResponseDto> analyzeProject(
            @RequestParam("projectName") String projectName,
            @RequestParam("dbEngine") String dbEngine,
            @RequestParam("scale") String scale,
            @RequestParam("prompt") String prompt,
            @RequestParam(value = "file", required = false) MultipartFile file) {

        String fileContent = "";
        if (file != null && !file.isEmpty()) {
            try {
                fileContent = fileExtractionService.extractTextFromFile(file);
            } catch (Exception e) {
                throw new RuntimeException("Dosya analiz edilirken okunma hatası oluştu: " + e.getMessage());
            }
        }

        SchemaRequestDto request = new SchemaRequestDto();
        request.setProjectName(projectName);
        request.setDbEngine(dbEngine);
        request.setScale(scale);
        request.setPrompt(prompt);

        AnalysisResponseDto analysis = geminiService.analyzeProject(request, fileContent);
        return ResponseEntity.ok(analysis);
    }

    @PostMapping("/generate")
    public ResponseEntity<SchemaResponseDto> generateSchema(
            @RequestParam(value = "schemaId", required = false) Long schemaId,
            @RequestParam("projectName") String projectName,
            @RequestParam("dbEngine") String dbEngine,
            @RequestParam("scale") String scale,
            @RequestParam("prompt") String prompt,
            @RequestParam(value = "selectedRequirements", required = false) List<String> selectedRequirements,
            @RequestParam(value = "file", required = false) MultipartFile file) {

        String fileContent = "";
        if (file != null && !file.isEmpty()) {
            try {
                fileContent = fileExtractionService.extractTextFromFile(file);
            } catch (Exception e) {
                throw new RuntimeException("Dosya üretilirken okunma hatası oluştu: " + e.getMessage());
            }
        }

        SchemaRequestDto request = new SchemaRequestDto();
        request.setSchemaId(schemaId);
        request.setProjectName(projectName);
        request.setDbEngine(dbEngine);
        request.setScale(scale);
        request.setPrompt(prompt);
        request.setSelectedRequirements(selectedRequirements);

        SchemaResponseDto result = geminiService.generateSchema(request, fileContent, file != null ? file.getOriginalFilename() : null);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/history")
    public ResponseEntity<List<SavedSchema>> getHistory() {
        return ResponseEntity.ok(geminiService.getAllHistory());
    }

    @GetMapping("/{id}")
    public ResponseEntity<SavedSchema> getProjectById(@PathVariable Long id) {
        return ResponseEntity.ok(geminiService.getProjectById(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteProject(@PathVariable Long id) {
        geminiService.deleteProject(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/chat")
    public ResponseEntity<ChatResponseDto> chatWithArchitect(@RequestBody ChatRequestDto request) {
        try {
            ChatResponseDto response = geminiService.chatWithArchitect(request);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().build();
        }
    }
}