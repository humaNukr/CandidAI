# CandidAI

Вебсервіс і REST API для рекрутингу на **Java 25** та **Spring Boot 4.1.1**: вакансії, подання заявок, AI-скринінг резюме та документів через Gemini, планування співбесід і сповіщення.

**Стек:** Spring Modulith 2.1.1, Spring Data JPA + Liquibase, PostgreSQL 17, Spring Security (JWT + сесії), Spring AI 2.1.0, Spring Batch, Spring Cache, Thymeleaf + Bootstrap 5.3.3, ShedLock, custom `candidai-spring-boot-starter`.

---

## Швидкий старт

### Локальна розробка
```bash
# 1. Підняти PostgreSQL 17 (localhost:5432, db: candidai, user: candidai_user / secret)
docker compose up -d

# 2. Запустити застосунок (http://localhost:8080)
./gradlew bootRun
```

Корисні адреси після запуску:
- Веб-інтерфейс: `http://localhost:8080/vacancies`
- Swagger UI: `http://localhost:8080/swagger-ui.html` (у профілі `prod` вимкнено)
- Actuator: `/actuator/health`, `/actuator/info` (публічні), інші ендпоінти — для `ROLE_ADMIN`

Перевірка коду та тестів:
```bash
./gradlew checkstyleMain checkstyleTest test e2eTest jacocoTestReport bootJar
```

### Production (Docker Compose + Nginx)
```bash
cp .env.example .env   # заповнити POSTGRES_PASSWORD, JWT_SECRET, BOOTSTRAP_ADMIN_*
docker compose -f compose.prod.yaml up -d --build
```
Для першого входу в `prod` (`SEED_DATA_ENABLED=false`) адміністратора створює `AdminBootstrapInitializer` зі змінних `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` та `BOOTSTRAP_ADMIN_NAME`.

---

## Модулі

Проєкт побудовано як модульний моноліт на Spring Modulith із окремим Gradle-стартером:

* `vacancy` — вакансії, фільтри та видимість (`RECRUITER`/`ADMIN` бачать усі статуси, публічно та для `CANDIDATE` — лише `OPEN`).
* `recruitment` — заявки кандидатів, воронка відбору, стратегії оцінювання за категорією вакансії, інтерв'ю-фідбеки та CSV-експорт (`applicationExportJob` у `BATCH_EXPORT_DIR`, у Docker — `/app/batch-exports`).
* `company` — довідник компаній із кешуванням (`CacheConfig`).
* `interview` — планування, перенесення та статус інтерв'ю.
* `assessment` — асинхронний AI-скринінг за `ApplicationSubmittedEvent` і мультимодальний аналіз завантажених зображень документів.
* `notification` — асинхронні Email і Telegram-сповіщення за доменними подіями.
* `user` — користувачі, паролі Argon2id, JWT/bootstrap і ролі (`CANDIDATE`, `TECH_LEAD`, `RECRUITER`, `ADMIN`).
* `common` — спільні винятки й RFC 9457 `ProblemDetail`, AOP-аудит (`@Audited`) + планове очищення (`ShedLock`), логування/MDC з `X-Trace-Id`, ETag та конфігурація безпеки.
* `candidai-spring-boot-starter` — автоконфігурація загальних заголовків/метаданих відповіді (`CommonResponseMetadataFilter`).

---

## Основні бізнес-правила та стани

### Вакансії (`VacancyStatus`)
```text
             ┌──────────────────┐
             │                  ▼
  DRAFT ──▶ OPEN ◀──▶ PAUSED ──▶ CLOSED ──▶ ARCHIVED
    │        │          │                      ▲
    └────────┴──────────┴──────────────────────┘
```
- Створення дозволене в `DRAFT` або `OPEN` (дефолт); перехід у той самий стан є no-op; `ARCHIVED` — термінальний стан.
- Унікальна пара `(authorId, title)` серед активних записів (`409 Conflict`), перевірка `salaryMin <= salaryMax` (`400 Bad Request`).
- Видалення (`DELETE`) виконує soft delete (`deleted = true`). Публічні/кандидатські запити до не-`OPEN` чи видалених вакансій повертають `404`.

### Заявки та скринінг (`ApplicationStatus`)
```text
  APPLIED ──▶ SCREENING ──▶ INTERVIEW ──▶ OFFER ──▶ HIRED
     │            │             │           │
     └────────────┴─────────────┴───────────┴──▶ REJECTED
```
- Подавати заявку можна лише на `OPEN` вакансію з унікальною парою `(vacancyId, email)`; телефон валідується за ITU-T E.164. Редагувати контакти можна лише на етапі `APPLIED`.
- `ApplicationSubmittedEvent` асинхронно запускає AI-скринінг (`passed == true` → `SCREENING`, `passed == false` → `REJECTED`, при технічному збої статус лишається `APPLIED` для повторного запуску).
- Переходи йдуть строго послідовно; повернення назад неможливі; `HIRED` і `REJECTED` — термінальні. Перехід у `REJECTED` вимагає коментар (`400`), додавання фідбеку доступне лише в `INTERVIEW` (`422`).
- Перед `OFFER` запускається оцінювання фідбеків (`REJECT` блокує перехід із `422`):
  - `ENGINEERING`: `avgScore >= 4.0` і жодного голосу `REJECT`;
  - `MANAGEMENT`: `avgScore >= 3.5` і більшість `HIRE` (`hireVotes > rejectVotes`);
  - інші категорії: `avgScore >= 3.0` (за відсутності фідбеків завжди `REJECT`).

### Формат помилок REST API
Усі API-помилки повертаються у форматі RFC 9457 (`ProblemDetail`): `400` (валідація, некоректний JSON, помилка читання файлу), `404` (ресурс не знайдено/приховано), `409` (дублікат або конфлікт стану), `422` (невалідний перехід чи бізнес-правило).

---

## Безпека, Web UI та доступи

У застосунку налаштовано 4 ланцюги `SecurityFilterChain`:
1. `@Order(1)` `/actuator/**` — публічні `health`/`info`, решта вимагає `ROLE_ADMIN`.
2. `@Order(2)` `/api/**` — stateless JWT Bearer, без CSRF, відповіді 401/403 у `ProblemDetail`.
3. `@Order(3)` `/v3/api-docs/**`, `/swagger-ui/**` — відкриті лише поза `prod` із CSP для Swagger UI.
4. `@Order(4)` Web UI — сесійна автентифікація (`formLogin` на `/login`), CSRF-захист, `script-src 'self'` CSP, локалізація `UA`/`EN`.

Основні веб-маршрути: `/vacancies`, `/vacancies/new`, `/vacancies/{id}/apply`, `/vacancies/{id}/applications`, `/interviews`, `/interviews/my`, `/companies`, `/assessments`, `/admin/batch`.

Локальні демо-акаунти (`application.yaml`, паролі перевизначаються через `SEED_*_PASSWORD`, у `prod` вимкнені):
* `admin@candidai.com` / `AdminPass123!` (`ADMIN`)
* `recruiter@candidai.com` / `RecruiterPass123!` (`RECRUITER`)
* `techlead@candidai.com` / `TechLeadPass123!` (`TECH_LEAD`)
* `candidate@candidai.com` / `CandidatePass123!` (`CANDIDATE`)

---

## Документація у `docs/`

Детальні архітектурні схеми та результати перевірок по практичних роботах:
* [`practice-7-report.md`](docs/practice-7-report.md) · [`practice-8-report.md`](docs/practice-8-report.md) · [`practice-9-report.md`](docs/practice-9-report.md) · [`practice-10-report.md`](docs/practice-10-report.md) · [`practice-11-report.md`](docs/practice-11-report.md) · [`practice-12-report.md`](docs/practice-12-report.md) · [`practice-13-report.md`](docs/practice-13-report.md)
