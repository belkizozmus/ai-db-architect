package com.belkizozmus.aidbarchitect.dto;

import lombok.Data;
import java.util.List;

@Data
public class SchemaResponseDto {
    private String projectName;
    private String generatedSql; 
    private String generatedIndexes; 
    private String generatedDiagram;
    private List<TableDto> tables; 
}