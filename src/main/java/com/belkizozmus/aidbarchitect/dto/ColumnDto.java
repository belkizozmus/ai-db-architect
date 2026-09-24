package com.belkizozmus.aidbarchitect.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ColumnDto {
    private String name;
    private String type; 
    
    @JsonProperty("isPrimaryKey")
    private boolean primaryKey;
    
    @JsonProperty("isForeignKey")
    private boolean foreignKey;
    
    private String referencesTable; 
}