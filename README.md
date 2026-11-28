# AI DB Architect

Doğal dilde anlatılan proje gereksinimlerini analiz ederek eksik modülleri tespit eden, ER diyagramı çizen ve çalıştırılabilir SQL şemaları üreten yapay zeka destekli veritabanı tasarım aracı.

## Özellikler

- **Doğal dilden şema üretimi:** Proje özetinden Gemini API ile yapısal veri modeli ve `CREATE TABLE` script'leri üretir.
- **Gereksinim analizi:** Sektörü tespit eder, mevcut modülleri listeler ve eksik olabilecek gereksinimleri etki ve kritiklik seviyesiyle önerir.
- **Modül seçimi:** Önerilen modüller seçilerek şemaya dahil edilir; her modül için "AI'ya Danış" ile detay sorulabilir.
- **ER diyagramı:** Tablolar, kolonlar, PK/FK ve ilişkiler görselleştirilir.
- **İndeks önerileri:** Şema için `CREATE INDEX` önerileri üretilir.
- **AI Mimar:** Tasarımı inceleme, performans ve güvenlik değerlendirmesi, geliştirme önerileri ve serbest soru-cevap sunan sohbet paneli.
- **Geçmiş projeler:** Üretilen şemalar kaydedilir, yeniden açılabilir ve silinebilir.
- **Doküman yükleme:** Mevcut analiz dokümanı isteğe bağlı olarak yüklenebilir.

## Ekran Görüntüleri

| Yeni Proje | Gereksinim Analizi |
| --- | --- |
| ![Yeni Proje](docs/screenshots/01-yeni-proje.png) | ![Gereksinim Analizi](docs/screenshots/02-gereksinim-analizi.png) |

| ER Diyagramı ve AI Mimar | SQL ve İndeks Önerileri |
| --- | --- |
| ![ER Diyagramı](docs/screenshots/04-er-diyagrami.png) | ![SQL ve İndeksler](docs/screenshots/05-sql-ve-indeksler.png) |

## Teknoloji Yığını

| Katman | Teknoloji |
| --- | --- |
| Backend | Java, Spring Boot, Spring Data JPA, Maven |
| Frontend | Tailwind CSS (`static/index.html`) |
| Veritabanı | PostgreSQL |
| Yapay Zeka | Google Gemini API |

## Kurulum

**Gereksinimler:** Java 17+, bir veritabanı bağlantısı ve [Google AI Studio](https://aistudio.google.com/) üzerinden alınmış Gemini API anahtarı.

```bash
git clone https://github.com/<kullanici-adi>/ai-db-architect.git
cd ai-db-architect
```

Ortam değişkenlerini tanımladıktan sonra uygulamayı başlatın:

```bash
# Linux / macOS
./mvnw spring-boot:run

# Windows
mvnw.cmd spring-boot:run
```

Uygulama varsayılan olarak `http://localhost:8080` adresinde çalışır.

## Yapılandırma

Hassas bilgiler `application.properties` içinde ortam değişkenlerine bağlanır ve depoya eklenmez:

```properties
gemini.api.key=${GEMINI_API_KEY}
spring.datasource.url=${DB_URL}
spring.datasource.username=${DB_USERNAME}
spring.datasource.password=${DB_PASSWORD}
```

## Kullanım

1. **Yeni Proje** sayfasında veritabanı motorunu, ölçeği ve proje adını seçin.
2. Proje özetini kendi cümlelerinizle yazın ve **Akıllı Analizi Başlat**'a tıklayın.
3. Önerilen eksik modülleri seçin ve **Seçilenleri Ekle ve Mimariyi Tasarla**'ya tıklayın.
4. ER diyagramını, SQL kodunu ve indeks önerilerini inceleyin; AI Mimar ile şema üzerinde sohbet edin.
5. Önceki tasarımlara **Geçmiş Projeler** sayfasından ulaşın.

## Veri Modeli

Üretilen şemalar `saved_schemas` tablosunda saklanır:

| Sütun | Tip | Açıklama |
| --- | --- | --- |
| `id` | `BIGSERIAL` (PK) | Benzersiz kimlik |
| `project_name` | `VARCHAR(100)` | Şemanın adı |
| `user_prompt` | `TEXT` | Kullanıcının girdiği proje özeti |
| `generated_json` | `TEXT` | Gemini'den dönen yapısal veri |
| `generated_sql` | `TEXT` | Üretilen `CREATE TABLE` script'leri |
| `created_at` | `TIMESTAMP WITH TIME ZONE` | Oluşturulma tarihi |

Sohbet geçmişi ayrıca `ChatMessage` entity'si ile saklanır.

## Kapsam Dışı

- NoSQL veritabanı desteği
- Veritabanına doğrudan bağlanıp tablo oluşturma (yalnızca SQL kodu verilir)