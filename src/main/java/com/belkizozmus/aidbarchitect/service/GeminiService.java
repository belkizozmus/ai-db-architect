package com.belkizozmus.aidbarchitect.service;

import com.belkizozmus.aidbarchitect.dto.AnalysisResponseDto;
import com.belkizozmus.aidbarchitect.dto.ChatRequestDto;
import com.belkizozmus.aidbarchitect.dto.ChatResponseDto;
import com.belkizozmus.aidbarchitect.dto.SchemaRequestDto;
import com.belkizozmus.aidbarchitect.dto.SchemaResponseDto;
import com.belkizozmus.aidbarchitect.entity.ChatMessage;
import com.belkizozmus.aidbarchitect.entity.SavedSchema;
import com.belkizozmus.aidbarchitect.repository.ChatMessageRepository;
import com.belkizozmus.aidbarchitect.repository.SavedSchemaRepository;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonParser; 
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class GeminiService {

    private final SavedSchemaRepository savedSchemaRepository;
    private final ChatMessageRepository chatMessageRepository; 

    @Value("${gemini.api.key}")
    private String apiKey;

    public GeminiService(SavedSchemaRepository savedSchemaRepository, ChatMessageRepository chatMessageRepository) {
        this.savedSchemaRepository = savedSchemaRepository;
        this.chatMessageRepository = chatMessageRepository;
    }

    @Transactional
    public ChatResponseDto chatWithArchitect(ChatRequestDto request) {
        RestTemplate restTemplate = new RestTemplate();
        ObjectMapper objectMapper = new ObjectMapper();

        String url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.6-flash:generateContent?key=" + apiKey;

        try {
            String systemInstruction = "Sen uzman bir Yazılım Mimarı ve Veritabanı Danışmanısın. Kullanıcı seninle bir takım arkadaşı gibi konuşacaktır.\n"
                    + "KURALLAR:\n"
                    + "1. Sorulara cevap verirken daima 'Mevcut Proje ve Şema' bilgisini dikkate al.\n"
                    + "2. Daha önce analiz edilen modülleri unutma. Her öneriyi projenin mevcut yapısıyla ilişkilendir.\n"
                    + "3. Gereksiz genel bilgiler verme. Doğrudan proje özelinde konuş.\n"
                    + "4. Eğer kullanıcı yanlış bir karar veriyorsa (Örn: 'Şifreleri düz metin tutalım', 'Her şeyi tek tabloya koyalım'), neden yanlış olduğunu teknik gerekçelerle açıkla ve daha iyi bir alternatif öner.\n"
                    + "5. Amacın sadece cevap vermek değil, projeyi mümkün olan en kaliteli, güvenli ve ölçeklenebilir hale getirmektir.\n"
                    + "6. Markdown formatında, okunabilir ve profesyonel bir dille yanıt ver.";

            SavedSchema schema = savedSchemaRepository.findById(request.getSchemaId())
                    .orElseThrow(() -> new RuntimeException("Proje bulunamadı!"));

            ChatMessage userMsg = new ChatMessage();
            userMsg.setSavedSchema(schema);
            userMsg.setSender("USER");
            userMsg.setTargetModule(request.getTargetModule());
            userMsg.setMessage(request.getUserMessage());
            chatMessageRepository.save(userMsg);

            List<ChatMessage> history = chatMessageRepository.findBySavedSchemaIdOrderByCreatedAtAsc(schema.getId());

            String combinedPrompt = buildSystemPrompt(schema, history, request.getTargetModule(), request.getCurrentPhase()) 
                                    + "\n\nKULLANICININ MESAJI: " + request.getUserMessage();

            
            String requestBody = buildGeminiRequestBody(systemInstruction, combinedPrompt);
            String response = sendRequestWithRetry(url, requestBody, restTemplate);
            String aiReply = extractTextFromGeminiResponse(response, objectMapper);

            try {
                JsonNode rootNode = objectMapper.readTree(aiReply);
            
                boolean isReviewRequest = request.getUserMessage().toLowerCase().contains("inceleme");

                if (rootNode.has("is_modified") && rootNode.get("is_modified").asBoolean() && !isReviewRequest) {
                    if (rootNode.has("updated_sql") && !rootNode.get("updated_sql").isNull()) {
                        schema.setGeneratedSql(rootNode.get("updated_sql").asText());
                    }
                    if (rootNode.has("updated_indexes") && !rootNode.get("updated_indexes").isNull()) {
                        schema.setGeneratedIndexes(rootNode.get("updated_indexes").asText());
                    }
                    if (rootNode.has("updated_diagram") && !rootNode.get("updated_diagram").isNull()) {
                        schema.setGeneratedDiagram(rootNode.get("updated_diagram").asText());
                    }
                    savedSchemaRepository.save(schema);
                }
            } catch (Exception e) {
                System.out.println("JSON Parse hatası veya düz metin geldi: " + e.getMessage());
            }

            ChatMessage aiMsg = new ChatMessage();
            aiMsg.setSavedSchema(schema);
            aiMsg.setSender("AI");
            aiMsg.setTargetModule(request.getTargetModule());
            aiMsg.setMessage(aiReply);
            chatMessageRepository.save(aiMsg);
            ChatResponseDto responseDto = new ChatResponseDto();
            responseDto.setReply(aiReply);
            return responseDto;

        } catch (Exception e) {
            throw new RuntimeException("Sohbet sırasında bir hata oluştu: " + e.getMessage(), e);
        }
    }

    private String buildSystemPrompt(SavedSchema schema, List<ChatMessage> history, String targetModule, String currentPhase) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("SENİN ROLÜN: Sen çok tecrübeye sahip kıdemli bir Veritabanı Mimarısın.\n");
        prompt.append("GÖREVİN: Kullanıcının veritabanı tasarımını geliştirmek, sorularını yanıtlamak ve SQL mimarisini optimize etmektir. Asla genel geçer cevaplar verme, doğrudan projenin tabloları üzerinden konuş.\n\n");

        prompt.append("--- PROJE BAĞLAMI ---\n");
        prompt.append("Proje Adı: ").append(schema.getProjectName()).append("\n");
        prompt.append("Veritabanı Motoru: ").append(schema.getDbEngine()).append("\n");
        prompt.append("Ölçek: ").append(schema.getScale()).append("\n");
        prompt.append("Proje Özeti: ").append(schema.getUserPrompt()).append("\n\n");

        if (schema.getGeneratedSql() != null && !schema.getGeneratedSql().isEmpty()) {
            prompt.append("MEVCUT VERİTABANI TASARIMI (SQL):\n ").append(schema.getGeneratedSql()).append("\n\n");
        }
        if (schema.getGeneratedIndexes() != null && !schema.getGeneratedIndexes().isEmpty()) {
            prompt.append("MEVCUT İNDEKS ŞEMASI:\n ").append(schema.getGeneratedIndexes()).append("\n\n");
        }

        if ("ANALYSIS".equals(currentPhase)) {
            prompt.append("DİKKAT: Kullanıcı şu an GEREKSİNİM ANALİZİ aşamasındadır. Henüz SQL veya tablo üretilmemiştir. Sadece mantıksal gereksinimler, iş kuralları ve eksik modüller üzerine odaklan.\n\n");
        }

        if (targetModule != null && !targetModule.isEmpty()) {
            prompt.append("DİKKAT: Kullanıcı şu anda [").append(targetModule).append("] modülü üzerine odaklanmış durumda. Lütfen cevaplarını özellikle bu modülün tabloları ve iş mantığı etrafında şekillendir.\n\n");
        }

        prompt.append("--- SOHBET GEÇMİŞİ ---\n");
        if (history != null && !history.isEmpty()) {
            for (ChatMessage msg : history) {
                String cleanMessage = msg.getMessage()
                        .replace("\"", "")
                        .replace("\\", "")
                        .replace("\n", " ")
                        .replace("\r", " ");
                
                if ("USER".equals(msg.getSender())) {
                    prompt.append("KULLANICI: ").append(cleanMessage).append("\n");
                } else {
                    prompt.append("MIMAR: ").append(cleanMessage).append("\n");
                }
            }
        }
        
        prompt.append("\nŞİMDİ KULLANICININ SON İSTEĞİNE YANIT VER. EĞER TABLO DEĞİŞİKLİĞİ İSTENİYORSA AVANTAJ/DEZAVANTAJLARINI AÇIKLA.\n");
        prompt.append("DİKKAT - JSON ÇIKTI KURALLARI:\n");
        prompt.append("Yanıtını KESİNLİKLE aşağıdaki JSON formatında döndürmelisin:\n");
        prompt.append("{\n");
        prompt.append("  \"answer\": \"Kullanıcıya vereceğin metinsel cevap, özet ve risk analizleri.\",\n");
        prompt.append("  \"is_modified\": false, // KESİNLİKLE HER ZAMAN false GÖNDER. Asla kendi başına şemayı güncelleme. Sadece şema önerilerinde bulun, kullanıcı onay verirse ben güncelleyeceğim.sadece sohbet ediyorsan false yap.\n");
        prompt.append("  \"updated_sql\": \"Eğer is_modified true ise GÜNCELLENMİŞ TÜM SQL KODU (değilse null)\",\n");
        prompt.append("  \"updated_diagram\": \"Eğer is_modified true ise GÜNCELLENMİŞ TÜM MERMAID ER DİYAGRAMI (değilse null)\",\n");
        prompt.append("  \"updated_indexes\": \"Eğer is_modified true ise GÜNCELLENMİŞ TÜM İNDEKS KODLARI (değilse null)\"\n");
        prompt.append("}\n");

        return prompt.toString();
    }


    public AnalysisResponseDto analyzeProject(SchemaRequestDto request, String fileContent) {
        RestTemplate restTemplate = new RestTemplate();
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        objectMapper.configure(JsonParser.Feature.ALLOW_UNQUOTED_CONTROL_CHARS, true);

        String url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.6-flash:generateContent?key=" + apiKey;

        try {
            String combinedPrompt = "Proje Adı: " + request.getProjectName() + "\nProje Özeti: " + request.getPrompt();
            if (fileContent != null && !fileContent.trim().isEmpty()) {
                combinedPrompt += "\n\n--- YÜKLENEN ANALİZ DOKÜMANI İÇERİĞİ ---\n" + fileContent;
            }

            String systemInstruction = "Sen kıdemli bir İş Analisti (Senior Business Analyst) ve Yazılım Mimarısın (Software Architect). Görevin, kullanıcının girdiği proje özetini ve (varsa) yüklenen dokümanı semantik olarak analiz etmektir.\n"
                    + "VİZYON VE HEDEF: Bu analizin amacı SQL, ER Diyagramı veya veritabanı tasarımı üretmek DEĞİLDİR. "
                    + "Asıl amaç, daha sonraki aşamada üretilecek veritabanı şemasının eksiksiz, ölçeklenebilir ve sektör standartlarına uygun olmasını sağlayacak 'Eksik Gereksinimleri' önceden belirlemektir.\n\n"
                    + "GÖREV ADIMLARI:\n"
                    + "1. Projenin hangi sektöre ait olduğunu (projectDomain) tespit et (Örn: E-Ticaret, CRM, Hastane, Okul, Banka vb.).\n"
                    + "2. Mevcut girdilerden yola çıkarak sistemde halihazırda bulunan modülleri (detectedModules) çıkar (Örn: Kullanıcı, Ürün, Sipariş).\n"
                    + "3. Sektör standartlarını ve yazılım mühendisliği kurallarını dikkate alarak sistemde eksik olan, eklenmesi durumunda mimariyi mükemmelleştirecek fonksiyonel ve fonksiyonel olmayan eksik gereksinimleri (missingRequirements) belirle.\n"
                    + "4. Belirlediğin eksik gereksinimleri öncelik sırasına göre ('Kritik', 'Önerilir', 'Opsiyonel') diz ve her biri için kısa bir gerekçe/açıklama ile veritabanı etki analizini (+2 tablo, +1 kolon eklenmesi gibi) yaz.\n"
                    + "5. Kesinlikle SQL, tablo yapısı veya Mermaid kodu üretme. Sadece analize odaklan.\n\n"
                    + "ÇIKTI FORMATI (YALNIZCA AŞAĞIDAKİ JSON YAPISINI DÖNDÜR, MARKDOWN KULLANMA):\n"
                    + "{\n"
                    + "  \"projectDomain\": \"Sektör Adı\",\n"
                    + "  \"detectedModules\": [\"Modül1\", \"Modül2\"],\n"
                    + "  \"missingRequirements\": [\n"
                    + "    {\n"
                    + "      \"name\": \"Gereksinim Adı\",\n"
                    + "      \"description\": \"Kısa Açıklama\",\n"
                    + "      \"priority\": \"Kritik / Önerilir / Opsiyonel\",\n"
                    + "      \"impactAnalysis\": \"Veritabanına olası etkisi\"\n"
                    + "    }\n"
                    + "  ]\n"
                    + "}";

            String requestBody = buildGeminiRequestBody(systemInstruction, combinedPrompt);
            String response = sendRequestWithRetry(url, requestBody, restTemplate);
            
            String jsonText = extractTextFromGeminiResponse(response, objectMapper);
            AnalysisResponseDto responseDto = objectMapper.readValue(jsonText, AnalysisResponseDto.class);

            SavedSchema draftSchema = new SavedSchema();
            draftSchema.setProjectName(request.getProjectName());
            draftSchema.setDbEngine(request.getDbEngine());
            draftSchema.setScale(request.getScale());
            draftSchema.setUserPrompt(request.getPrompt());
            draftSchema.setCreatedAt(LocalDateTime.now());
            
            draftSchema = savedSchemaRepository.save(draftSchema); 
            responseDto.setSchemaId(draftSchema.getId()); 
            
            return responseDto;

        } catch (Exception e) {
            throw new RuntimeException("Gereksinim analizi yapılırken hata oluştu: " + e.getMessage(), e);
        }
    }
    
    public SchemaResponseDto generateSchema(SchemaRequestDto request, String fileContent, String fileName) {
        RestTemplate restTemplate = new RestTemplate();
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        objectMapper.configure(JsonParser.Feature.ALLOW_UNQUOTED_CONTROL_CHARS, true);

        String url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.6-flash:generateContent?key=" + apiKey;

        try {
            String combinedPrompt = "Proje Adı: " + request.getProjectName() + "\nÖlçek: " + request.getScale() + "\nOrijinal Özet: " + request.getPrompt();
            if (fileContent != null && !fileContent.trim().isEmpty()) {
                combinedPrompt += "\n\n--- ORIJINAL DOKÜMAN İÇERİĞİ ---\n" + fileContent;
            }

            
            if (request.getSelectedRequirements() != null && !request.getSelectedRequirements().isEmpty()) {
                combinedPrompt += "\n\n--- KULLANICI TARAFINDAN ONAYLANAN VE SİSTEME ENTEGRE EDİLMESİ GEREKEN YENİ GEREKSİNİMLER ---\n";
                for (String req : request.getSelectedRequirements()) {
                    combinedPrompt += "- " + req + "\n";
                }
            }

            String systemInstruction = "Sen " + request.getDbEngine() + " uzmanı bir Veritabanı Mimarısın ve aynı zamanda Kıdemli bir İş Analistisin.\n"
                    + "GÖREVİN: Sana verilen orijinal proje girdileri ile kullanıcının sonradan onaylayıp eklediği 'YENİ GEREKSİNİMLERİ' birbiriyle çelişmeyecek şekilde harmanlamaktır. "
                    + "Tüm sistemi baştan beri bu özelliklere sahipmiş gibi doğal bir dille bütünleştir; Functional/Non-Functional gereksinimleri, iş kurallarını (business rules) ve kısıtları bu doğrultuda güncelle.\n"
                    + "Ardından, bu genişletilmiş nihai iş analizi üzerinden en optimum veritabanı şemasını, SQL kodlarını ve ER diyagramını tasarla.\n\n"
                    + "MERMAID ER DİYAGRAMI İÇİN KESİN KURALLAR (BUNLARA UYMAZSAN SİSTEM ÇÖKER):\n"
                    + "1. Diyagram metni KESİNLİKLE 'erDiagram' kelimesi ile başlamalıdır.\n"
                    + "2. Tablo isimlerinde ASLA boşluk, tire (-) veya Türkçe karakter KULLANMA. Sadece İngilizce karakterler ve alt_tire (_) kullan.\n"
                    + "3. Tabloların arasındaki ilişki okları SADECE Mermaid standartlarında olmalıdır (Örn: ||--o{, ||--||, }o--o{). Asla -> veya 1-N gibi şeyler yazma.\n"
                    + "4. Tablo sütunlarını mutlaka süslü parantezler { } arasına yaz ve kapatmayı unutma.\n"
                    + "5. Sütun veri tiplerinde KESİNLİKLE parantez, virgül, boşluk veya tek tırnak kullanma! (Örn: VARCHAR(255) yerine sadece VARCHAR, DECIMAL(10,2) yerine sadece DECIMAL, ENUM('Erkek', 'Kadin') yerine sadece ENUM yaz).\n"
                    + "6. Bir sütun için virgülle ayrılmış birden fazla anahtar (PK,FK) KULLANMA. Hem PK hem FK ise sadece PK yaz.\n"
                    + "7. İLİŞKİ ETİKETLERİNDE KESİNLİKLE TEK TIRNAK (') KULLANMA! Ve bir ilişkide sadece BİR TANE iki nokta (:) kullan. HATALI: A ||--o{ B : 'sahiptir' VEYA A ||--o{ B : yonetir : id. DOĞRU: A ||--o{ B : sahiptir\n"
                    + "8. Markdown bloğu (```) KULLANMA. Doğrudan JSON nesnesini döndür.\n\n"
                    + "9. Sütun tanımlarını SADECE 'VeriTipi SutunAdi Anahtar' formatında yaz (Örn: BIGINT user_id PK veya VARCHAR email). ASLA satıra PK veya FK kelimeleriyle başlama!\n"
                    + "ÇIKTI FORMATI (JSON):\n"
                    + "{\n"
                    + "  \"projectName\": \"" + request.getProjectName() + "\",\n"
                    + "  \"generatedDiagram\": \"erDiagram\\n Tablo1 ||--o{ Tablo2 : iliski ... (Geçerli ve TEK BİR MERMAID diyagramı üret, modüllere bölme)\"\n"
                    + "  \"generatedSql\": \"Temiz, çalışmaya hazır CREATE TABLE ve FOREIGN KEY komutları.\",\n"
                    + "  \"generatedIndexes\": \"Sen deneyimli bir Database Performance Engineer'sın. Görevin, oluşturulan veritabanı şemasına göre en optimum CREATE INDEX komutlarını üretmektir. İndeksleri ezbere oluşturma; önce uygulamanın muhtemel kullanım senaryolarını analiz et, ardından buna göre en uygun indeksleri belirle. Kullanıcı bazlı sorgular, yönetici panelleri, raporlama ekranları, tarih aralığı sorguları, WHERE, JOIN, ORDER BY, GROUP BY, HAVING ve sık kullanılan filtreleme işlemlerini dikkate al. Foreign Key sütunlarını değerlendir ancak her Foreign Key için otomatik indeks oluşturma; yalnızca performansa anlamlı katkı sağlayacak olanları indeksle. Eğer sorgular aynı anda birden fazla sütunu kullanıyorsa, ayrı tek sütunlu indeksler yerine uygun sütun sırasına sahip Composite (çok sütunlu) indeks oluşturmayı tercih et. Composite indekslerde sütun sırasını seçicilik (cardinality), filtreleme sıklığı ve sorgu kullanım sırasına göre belirle. PRIMARY KEY ve UNIQUE kısıtlarından dolayı zaten indekslenen sütunlar için tekrar CREATE INDEX oluşturma. Düşük seçiciliğe (low cardinality) sahip status, is_active, is_read, gender, type, customer_type gibi sütunlara tek başına indeks oluşturma; yalnızca başka sütunlarla birlikte sık kullanılıyorlarsa Composite indeks oluştur. Aynı sorguyu karşılayan gereksiz, tekrar eden veya çakışan indeksler üretme. Amacın mümkün olan en az sayıda ancak en yüksek performansı sağlayan indeksleri oluşturmaktır. İndeks isimlerini 'idx_tablo_sutun' veya Composite indekslerde 'idx_tablo_sutun1_sutun2' formatında adlandır. Çıktıda SADECE CREATE INDEX komutları bulunsun. Hiçbir açıklama, yorum, markdown veya ek metin üretme.\",\n"
                    + "1. JOIN Performansı: Tablo birleştirmelerinde kullanılacak Foreign Key sütunları için indeks öner. \\n"
                    + "2. WHERE Filtreleri: Sorgularda sıkça filtrelenecek sütunları (status, is_active, role, city, gender vb.) tespit et. \\n"
                    + "3. ORDER BY Optimizasyonu: Sıralama işlemlerinde yoğun kullanılacak tarih (created_at, start_date vb.) ve sıralama (display_order) alanlarını belirle. \\n"
                    + "4. GROUP BY Raporlamaları: Raporlama ve özet ekranlarında gruplama (GROUP BY) yapılacak alanları analiz et. \\n"
                    + "5. SEÇİCİLİK KURALI (CRITICAL): 'gender', 'status', 'is_active' gibi düşük seçiciliğe (low cardinality) sahip sütunlara ASLA tek başına indeks atama! Bu sütunları her zaman birlikte sorgulandıkları diğer sütunlarla (örneğin tarih veya kategori) birleştirerek en verimli Bileşik (Composite) indeksleri tasarla. \\n"
                    + "İndeks isimlerini 'idx_tablo_sutun' formatında adlandır ve çıktıda SADECE geçerli CREATE INDEX komutları bulunsun.\",\n"
                    + "}";

            String requestBody = buildGeminiRequestBody(systemInstruction, combinedPrompt);
            String response = sendRequestWithRetry(url, requestBody, restTemplate);
            
            String resultText = extractTextFromGeminiResponse(response, objectMapper);
            SchemaResponseDto responseDto = objectMapper.readValue(resultText, SchemaResponseDto.class);

            SavedSchema savedSchema = savedSchemaRepository.findById(request.getSchemaId())
                    .orElseThrow(() -> new RuntimeException("Proje taslağı bulunamadı! Lütfen önce analiz adımını tamamlayın. ID: " + request.getSchemaId()));
            
            savedSchema.setGeneratedJson(resultText);
            savedSchema.setGeneratedSql(responseDto.getGeneratedSql());
            savedSchema.setGeneratedIndexes(responseDto.getGeneratedIndexes());
            savedSchema.setGeneratedDiagram(responseDto.getGeneratedDiagram());
            if (fileName != null && !fileName.isEmpty()) {
                savedSchema.setUploadedFileName(fileName);
            }

            savedSchemaRepository.save(savedSchema);

            return responseDto;

        } catch (Exception e) {
            throw new RuntimeException("Veritabanı şeması üretilirken bir hata oluştu: " + e.getMessage(), e);
        }
    }


    private String buildGeminiRequestBody(String systemInstruction, String prompt) {
        String escapedSys = systemInstruction.replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
        String escapedPrompt = prompt.replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
        return "{\n" +
                "  \"system_instruction\": { \"parts\": [{ \"text\": \" " + escapedSys + " \" }] },\n" +
                "  \"contents\": [{ \"parts\": [{ \"text\": \" " + escapedPrompt + " \" }] }],\n" +
                "  \"generationConfig\": { \"responseMimeType\": \"application/json\" }\n" +
                "}";
    }

    private String extractTextFromGeminiResponse(String response, ObjectMapper objectMapper) throws Exception {
        JsonNode rootNode = objectMapper.readTree(response);
        return rootNode.path("candidates").get(0).path("content").path("parts").get(0).path("text").asText();
    }

    private String sendRequestWithRetry(String url, String requestBody, RestTemplate restTemplate) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<String> entity = new HttpEntity<>(requestBody, headers);
        
        int maxRetries = 3;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                return restTemplate.postForObject(url, entity, String.class);
            } catch (HttpServerErrorException | HttpClientErrorException e) {
                if ((e.getStatusCode() == HttpStatus.SERVICE_UNAVAILABLE || e.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS) && attempt < maxRetries) {
                    try {
                        Thread.sleep((long) Math.pow(2, attempt) * 1000); // 2s, 4s bekler
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    }
                } else {
                    throw new RuntimeException("API Hatası: " + e.getMessage(), e);
                }
            }
        }
        throw new RuntimeException("API'ye ulaşılamadı.");
    }

    
    public List<SavedSchema> getAllHistory() {
        return savedSchemaRepository.findAllByOrderByCreatedAtDesc();
    }

    public SavedSchema getProjectById(Long id) {
        return savedSchemaRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Proje bulunamadı. ID: " + id));
    }

    public void deleteProject(Long id) {
        if (savedSchemaRepository.existsById(id)) {
            savedSchemaRepository.deleteById(id);
        } else {
            throw new RuntimeException("Silinmek istenen proje bulunamadı. ID: " + id);
        }
    }
}