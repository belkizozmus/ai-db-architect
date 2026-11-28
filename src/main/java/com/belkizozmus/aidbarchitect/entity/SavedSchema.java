package com.belkizozmus.aidbarchitect.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Data
@Table(name = "Saved_Schemas")
public class SavedSchema {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 100)
    private String projectName;

    @Column(length = 50)
    private String dbEngine; 

    @Column(length = 50)
    private String scale; 

    @Column(columnDefinition = "NVARCHAR(MAX)")
    private String userPrompt;

    @Column(columnDefinition = "NVARCHAR(MAX)")
    private String generatedJson;

    @Column(columnDefinition = "NVARCHAR(MAX)")
    private String generatedSql;

    @Column(columnDefinition = "NVARCHAR(MAX)")
    private String generatedIndexes; 

    @Column(columnDefinition = "NVARCHAR(MAX)")
    private String generatedDiagram; 

    @Column(columnDefinition = "NVARCHAR(255)")
    private String uploadedFileName;        

    @OneToMany(mappedBy = "savedSchema", cascade = CascadeType.ALL, orphanRemoval = true)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private List<ChatMessage> chatMessages = new ArrayList<>();

    @Column(columnDefinition = "TEXT")
    private String projectStateJson;

    private LocalDateTime createdAt = LocalDateTime.now();

    
}