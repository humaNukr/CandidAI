# Звіт до Практичної роботи №13

## Тема: Інтеграція Spring AI (`ChatClient`, мультимодальний аналіз, Structured Output та збереження історії в БД)

---

## 1. Архітектура та розподіл задач у команді

Модуль `assessment` переведено з ручного `RestClient` + `ConcurrentHashMap` на **Spring AI (`2.1.0`)** із `spring-ai-starter-model-google-genai`, Java Records (`.entity()`), мультимодальними запитами (`.media()`) та збереженням історії в **PostgreSQL** через Liquibase і Spring Data JPA.

```mermaid
flowchart LR
    Client["HTTP / Multipart"] --> Ctrl["AssessmentController\nPOST /assessments/analyze-document\nGET /assessments/history"]
    Ctrl -->|"image/png, jpeg, webp"| Vision["DocumentVisionAnalysisService\nChatClient.media().entity()"]
    Ctrl -->|"status, contentType, Pageable"| Service["AssessmentServiceImpl"]
    Vision -->|"GEMINI_API_KEY заданий"| Model["Google GenAI ChatModel"]
    Vision -->|"Помилка / ключ не заданий"| Fallback["Детермінований FALLBACK"]
    Vision --> Repo["AiAnalysisRecordRepository\n(PostgreSQL: ai_analysis_records)"]
    Service --> Repo
```

### Розподіл задач за блоками

| Блок | Виконавець | Зона відповідальності |
|---|---|---|
| Блок 1 | Денис Корявець | Підключення `spring-ai-bom:2.1.0`, `ChatClient` із `defaultSystem`, переведення `GeminiAiScreeningService` на `.entity()`, видалення `GeminiProperties` / `GeminiApiModels` / Gemini WireMock, додавання `TestStubChatModel` |
| Блок 2 | Анастасія Заровська | Liquibase-міграція та JPA-сутність `AiAnalysisRecord`, `AiAnalysisRecordRepository` із фільтрацією та пагінацією, `DocumentVisionAnalysisService` (`.media()` + `FALLBACK`), видалення `InMemoryScreeningResultRepository` |
| Блок 3 | Артем Гриценко | REST-ендпоінти `POST /api/v1/assessments/analyze-document` та `GET /api/v1/assessments/history`, валідація/тайм-аут клієнта/`PropertyReferenceException`, інтеграційні тести `@IntegrationTest`, перевірка `curl` та звіт |

---

## 2. Опис реалізованих компонентів

### 2.1. Конфігурація Spring AI та скринінг резюме (Блок 1)

1. У [`build.gradle.kts`](../build.gradle.kts) та [`application.yaml`](../src/main/resources/application.yaml) підключено `spring-ai-bom:2.1.0`, `spring-ai-starter-model-google-genai`, налаштовано `spring.ai.google.genai.*` (`temperature: 0.2`) та `candidai.ai.request-timeout-ms: 15000`.
2. У [`AssessmentConfig.java`](../src/main/java/ua/edu/ukma/candidai/assessment/config/AssessmentConfig.java) зареєстровано `ChatClient screeningChatClient` із `defaultSystem(...)`, `com.google.genai.Client` з `HttpOptions.timeout(...)` і резервний `unavailableChatModel()` для старту без `GEMINI_API_KEY` (спільно з [`GoogleGenAiEnvironmentPostProcessor.java`](../src/main/java/ua/edu/ukma/candidai/assessment/config/GoogleGenAiEnvironmentPostProcessor.java)).
3. [`GeminiAiScreeningService.java`](../src/main/java/ua/edu/ukma/candidai/assessment/service/GeminiAiScreeningService.java) передає іменовані параметри (`.param(...)`) та мапить JSON-відповідь у `ScreeningEvaluationPayload` через `.entity(...)` із Jakarta Bean Validation (`@Min`, `@Max`, `@NotNull`, `@NotBlank`).

### 2.2. Історія AI-аналізів у PostgreSQL та мультимодальний сервіс (Блок 2)

1. У міграції [`V20261201_110000_create_ai_analysis_records_table.sql`](../src/main/resources/db/changelog/changeset/V20261201_110000_create_ai_analysis_records_table.sql) створено таблицю `ai_analysis_records` (18 колонок + індекси на `application_id`, `status`, `content_type`, `created_at`).
2. [`AiAnalysisRecord.java`](../src/main/java/ua/edu/ukma/candidai/assessment/model/AiAnalysisRecord.java), [`StringListJsonConverter.java`](../src/main/java/ua/edu/ukma/candidai/assessment/model/StringListJsonConverter.java) та [`AiAnalysisRecordRepository.java`](../src/main/java/ua/edu/ukma/candidai/assessment/repository/AiAnalysisRecordRepository.java) забезпечують збереження списків у JSON і вибірку `findHistory(status, contentType, pageable)`.
3. [`DocumentVisionAnalysisService.java`](../src/main/java/ua/edu/ukma/candidai/assessment/service/DocumentVisionAnalysisService.java) передає зображення через `.media(mimeType, resource)`, мапить у [`DocumentAnalysisPayload.java`](../src/main/java/ua/edu/ukma/candidai/assessment/dto/DocumentAnalysisPayload.java), фіксує `processingTimeMs`, а при збої моделі записує в БД детермінований `FALLBACK` без повернення HTTP 500.

### 2.3. REST API та тестування (Блок 3)

1. У [`AssessmentController.java`](../src/main/java/ua/edu/ukma/candidai/assessment/controller/AssessmentController.java) додано (доступ `RECRUITER`, `ADMIN`):
   - `POST /api/v1/assessments/analyze-document` (`multipart/form-data`): валідація файлу винесена в кастомну Bean Validation анотацію [`@ValidImageFile`](../src/main/java/ua/edu/ukma/candidai/assessment/validation/ValidImageFile.java) + [`ImageFileValidator`](../src/main/java/ua/edu/ukma/candidai/assessment/validation/ImageFileValidator.java) із перевіркою magic bytes та нормалізацією MIME через [`ImageFormat`](../src/main/java/ua/edu/ukma/candidai/assessment/validation/ImageFormat.java) (непорожній файл, ліміт `10MB`, типи `image/png`, `image/jpeg`, `image/webp` та локалізовані повідомлення з [`messages.properties`](../src/main/resources/messages.properties) -> `400 Validation Error` `ProblemDetail` через `HandlerMethodValidationException`; перевищення multipart-ліміту Tomcat `12MB` також перехоплюється через `MaxUploadSizeExceededException` у [`GlobalExceptionHandler.java`](../src/main/java/ua/edu/ukma/candidai/common/exception/GlobalExceptionHandler.java)).
   - `GET /api/v1/assessments/history`: фільтрація за `status`, `contentType` та `Pageable` (`size=20`, `sort=createdAt,desc`); невалідні поля сортування обробляються у [`GlobalExceptionHandler.java`](../src/main/java/ua/edu/ukma/candidai/common/exception/GlobalExceptionHandler.java) (`400 Bad Request`).
2. [`AssessmentServiceImpl.java`](../src/main/java/ua/edu/ukma/candidai/assessment/service/AssessmentServiceImpl.java) у `getScreeningResult` фільтрує записи за категорією `RESUME_SCREENING`, щоб аналіз окремих документів із `applicationId` не перекривав результат скринінгу резюме.
3. Наскрізні тести реалізовано в [`DocumentVisionAnalysisIntegrationTest.java`](../src/test/java/ua/edu/ukma/candidai/integration/DocumentVisionAnalysisIntegrationTest.java) з `@Primary TestStubChatModel` ([`ExternalServicesStubConfiguration.java`](../src/test/java/ua/edu/ukma/candidai/common/wiremock/ExternalServicesStubConfiguration.java)) і реальним PostgreSQL у Testcontainers: перевірено успішний аналіз із перевіркою `Media` у `Prompt`, збереження та фільтрацію історії, `400` на невалідний формат/розмір/сортування, `200 FALLBACK` при винятку моделі, `401` та `403`.

---

## 3. Перевірка роботи

### 3.1. Ручна перевірка через `curl` (жива модель `gemini-3.5-flash-lite` та режим `FALLBACK`)

Застосунок зібрано (`./gradlew bootJar`) та запущено з PostgreSQL ([`compose.yaml`](../compose.yaml)). Виконано авторизацію рекрутера та перевірено обидва режими роботи:

```bash
# 1. Жива модель (GEMINI_API_KEY заданий) -> 200 OK COMPLETED (1514 ms)
curl -s -X POST http://localhost:8091/api/v1/assessments/analyze-document \
  -H "Authorization: Bearer $TOKEN" \
  -F "file=@certificate.png;type=image/png" \
  -F "context=Backend Java Engineer with Cloud requirements"
```

```json
{
  "id": "87d29ba1-b619-4f0c-b03d-d84aa9c83de0",
  "applicationId": null,
  "vacancyId": null,
  "fileName": "certificate.png",
  "contentType": "image/png",
  "status": "COMPLETED",
  "analysis": {
    "documentCategory": "CERTIFICATE",
    "matchingScore": 90,
    "summary": "The document is a Certificate of Achievement awarded to Taras Shevchenko for the AWS Certified Solutions Architect - Associate credential. It also lists verified technical skills including Java 25, Spring Boot, PostgreSQL, and Docker, which strongly align with the backend Java and cloud requirements.",
    "keySkills": [
      "AWS Certified Solutions Architect - Associate",
      "Java 25",
      "Spring Boot",
      "PostgreSQL",
      "Docker"
    ],
    "recommendation": "PROCEED_TO_INTERVIEW",
    "fallback": false
  },
  "errorMessage": null,
  "processingTimeMs": 1514,
  "createdAt": "2026-12-01T22:40:49.010026800Z"
}
```

```bash
# 2. Непідтримуваний формат (PDF -> 400 Bad Request, RFC 9457 ProblemDetail)
curl -s -X POST http://localhost:8091/api/v1/assessments/analyze-document \
  -H "Authorization: Bearer $TOKEN" \
  -F "file=@sample.pdf;type=application/pdf"
```

```json
{
  "detail": "Input validation failed",
  "errors": {
    "file": "Непідтримуваний або пошкоджений формат зображення. Дозволені формати: image/png, image/jpeg, image/webp"
  },
  "instance": "/api/v1/assessments/analyze-document",
  "status": 400,
  "timestamp": "2026-12-01T22:41:12.405192100Z",
  "title": "Validation Error",
  "type": "https://candidai.ukma.edu.ua/errors/validation"
}
```

```bash
# 3. Завантаження PNG при відсутньому GEMINI_API_KEY -> 200 OK із FALLBACK та записом у БД
curl -s -X POST http://localhost:8091/api/v1/assessments/analyze-document \
  -H "Authorization: Bearer $TOKEN" \
  -F "file=@sample.png;type=image/png"
```

```json
{
  "id": "e885cc5b-0599-4128-abcb-693f29319f3e",
  "applicationId": null,
  "vacancyId": null,
  "fileName": "sample.png",
  "contentType": "image/png",
  "status": "FALLBACK",
  "analysis": {
    "documentCategory": "UNKNOWN",
    "matchingScore": 0,
    "summary": "Automated visual document analysis is temporarily unavailable. Manual review required.",
    "keySkills": [],
    "recommendation": "MANUAL_REVIEW",
    "fallback": true
  },
  "errorMessage": "AI document vision analysis failed: Gemini API key is not configured. AI screening is unavailable.",
  "processingTimeMs": 114,
  "createdAt": "2026-12-01T22:41:35.218403900Z"
}
```

```bash
# 4. Отримання історії аналізів із фільтрацією та пагінацією -> 200 OK
curl -s "http://localhost:8091/api/v1/assessments/history?status=COMPLETED&contentType=image/png&page=0&size=5" \
  -H "Authorization: Bearer $TOKEN"
```

```json
{
  "content": [
    {
      "id": "87d29ba1-b619-4f0c-b03d-d84aa9c83de0",
      "applicationId": null,
      "vacancyId": null,
      "fileName": "certificate.png",
      "contentType": "image/png",
      "status": "COMPLETED",
      "matchingScore": 90,
      "passed": true,
      "summary": "The document is a Certificate of Achievement awarded to Taras Shevchenko for the AWS Certified Solutions Architect - Associate credential. It also lists verified technical skills including Java 25, Spring Boot, PostgreSQL, and Docker, which strongly align with the backend Java and cloud requirements.",
      "category": "CERTIFICATE",
      "recommendation": "PROCEED_TO_INTERVIEW",
      "strengths": [],
      "weaknesses": [],
      "suggestedQuestions": [],
      "extractedHighlights": [
        "AWS Certified Solutions Architect - Associate",
        "Java 25",
        "Spring Boot",
        "PostgreSQL",
        "Docker"
      ],
      "errorMessage": null,
      "processingTimeMs": 1514,
      "createdAt": "2026-12-01T22:40:49.010026800Z"
    }
  ],
  "pageable": {
    "pageNumber": 0,
    "pageSize": 5,
    "sort": {
      "empty": false,
      "sorted": true,
      "unsorted": false
    },
    "offset": 0,
    "paged": true,
    "unpaged": false
  },
  "last": true,
  "totalElements": 1,
  "totalPages": 1,
  "size": 5,
  "number": 0,
  "sort": {
    "empty": false,
    "sorted": true,
    "unsorted": false
  },
  "first": true,
  "numberOfElements": 1,
  "empty": false
}
```

У `/v3/api-docs` зареєстровані обидва маршрути (`/api/v1/assessments/analyze-document`, `/api/v1/assessments/history`).
