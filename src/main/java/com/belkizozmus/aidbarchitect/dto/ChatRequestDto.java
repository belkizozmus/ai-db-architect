package com.belkizozmus.aidbarchitect.dto;

import lombok.Data;

@Data
public class ChatRequestDto {
    private Long schemaId;       
    private String targetModule; 
    private String userMessage;

    private String currentPhase;

    public String getCurrentPhase() {
        return currentPhase;
    }

    public void setCurrentPhase(String currentPhase) {
        this.currentPhase = currentPhase;
    }
}