package com.belkizozmus.aidbarchitect.dto;

import lombok.Data;
import java.util.List;

@Data
public class SchemaRequestDto {
    private String projectName;
    private String dbEngine;
    private String scale;
    private String prompt; 
    private List<String> selectedRequirements; 

    private Long schemaId;

    public Long getSchemaId() {
        return schemaId;
    }

    public void setSchemaId(Long schemaId) {
        this.schemaId = schemaId;
    }
}