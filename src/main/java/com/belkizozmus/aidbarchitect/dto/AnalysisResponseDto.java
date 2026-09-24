package com.belkizozmus.aidbarchitect.dto;

import java.util.List;

public class AnalysisResponseDto {
    private String projectDomain;
    private List<String> detectedModules; 
    private List<MissingRequirementDto> missingRequirements; 

    public String getProjectDomain() { return projectDomain; }
    public void setProjectDomain(String projectDomain) { this.projectDomain = projectDomain; }

    public List<String> getDetectedModules() { return detectedModules; }
    public void setDetectedModules(List<String> detectedModules) { this.detectedModules = detectedModules; }

    public List<MissingRequirementDto> getMissingRequirements() { return missingRequirements; }
    public void setMissingRequirements(List<MissingRequirementDto> missingRequirements) { this.missingRequirements = missingRequirements; }

    private Long schemaId;

    public Long getSchemaId() {
        return schemaId;
    }

    public void setSchemaId(Long schemaId) {
        this.schemaId = schemaId;
    }

}