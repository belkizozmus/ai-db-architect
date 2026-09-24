package com.belkizozmus.aidbarchitect.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Entity
@Data
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "schema_id", nullable = false)
    private SavedSchema savedSchema;

    @Column(nullable = false)
    private String sender; 

    @Column(columnDefinition = "TEXT", nullable = false)
    private String message;

    private String targetModule;

    @Column(columnDefinition = "TEXT")
    private String actionPayload; 

    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}