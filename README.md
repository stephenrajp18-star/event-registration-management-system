# Event Registration Management System (Backend API)

A **backend-only** RESTful service for **Event Registration Management System**, built with **Java 21**, **Spring Boot 3.5.7**, **Spring Security + JWT**, **Spring Data MongoDB**, and **MongoDB Atlas**.

> **Repository Layout:** `backend/` contains the Spring Boot + MongoDB Atlas REST API, and `frontend/` contains the React + Vite web application connected to `https://event-registration-management-system-314t.onrender.com`.

**GitHub Repository:** https://github.com/stephenrajp18-star/event-registration-management-system

---

## Table of Contents

1. [Project Overview](#project-overview)
2. [Assignment Objectives (FSD-07)](#assignment-objectives-fsd-07)
3. [Technology Stack](#technology-stack)
4. [Backend Architecture](#backend-architecture)
5. [Package Structure](#package-structure)
6. [MongoDB Collections & Indexes](#mongodb-collections--indexes)
7. [Authentication Flow & Authorization Roles](#authentication-flow--authorization-roles)
8. [Critical Capacity Enforcement Strategy](#critical-capacity-enforcement-strategy)
9. [REST API Endpoints](#rest-api-endpoints)
10. [Swagger / OpenAPI Documentation](#swagger--openapi-documentation)
11. [Prerequisites & Java Installation](#prerequisites--java-installation)
12. [MongoDB Atlas Configuration](#mongodb-atlas-configuration)
13. [Environment Variables](#environment-variables)
14. [Maven Commands & Running Locally](#maven-commands--running-locally)
15. [Running Tests](#running-tests)
16. [Testing APIs with Postman](#testing-apis-with-postman)
17. [Git Branching Strategy](#git-branching-strategy)

---

## Project Overview

The Event Registration Management System enables **ORGANIZER** users to create and manage events with strict seat limits while allowing **USER** accounts to browse open events, register concurrently without overbooking, and inspect their registration status. All application state is persisted in **MongoDB Atlas** with database-level unique constraints, atomic conditional updates, and multi-document transactions.

---

## Assignment Objectives 

- Implement JWT-based user registration and authentication with BCrypt password hashing.
- Enforce role-based access control (`USER`, `ORGANIZER`) and resource ownership at the backend.
- Persist all users, events, and registrations in MongoDB Atlas (no in-memory or hardcoded storage).
- **Critical Business Rule:** Automatically close event registration (`status = FULL`) once `maximumCapacity` is reached, preventing overbooking, negative `availableSeats`, or duplicate registrations under concurrent load.
- Provide standardized JSON error responses (`@RestControllerAdvice`) and interactive OpenAPI/Swagger documentation.

---

## Technology Stack

| Layer | Technology |
| :--- | :--- |
| Language | Java 21 (LTS) |
| Framework | Spring Boot 3.5.7 (Spring Web) |
| Build Tool | Apache Maven |
| Database | MongoDB Atlas (Spring Data MongoDB) |
| Security | Spring Security (Stateless) + JJWT `0.12.6` + BCrypt |
| Validation | Jakarta Bean Validation (`@Valid`, custom `@PasswordMatches`) |
| API Docs | Springdoc OpenAPI / Swagger UI (`2.8.14`) |
| Testing | JUnit 5, Mockito, Spring MockMvc, Spring Security Test |
| VCS | Git & GitHub |

---

## Backend Architecture

```text
HTTP Client / Postman / Swagger UI
        │
        ▼
[ Security Filter Chain ] ──► JwtAuthenticationFilter (validates Bearer JWT)
        │                     RestAuthenticationEntryPoint (401 JSON)
        │                     RestAccessDeniedHandler (403 JSON)
        ▼
[ Controller Layer ]      ──► AuthController, EventController,
        │                     RegistrationController, OrganizerController
        │                     (@Valid DTO input + GlobalExceptionHandler)
        ▼
[ Service Layer ]         ──► AuthService, EventService,
        │                     RegistrationService (atomic findAndModify + transactions),
        │                     OrganizerService
        ▼
[ Repository Layer ]      ──► UserRepository, EventRepository, RegistrationRepository,
        │                     MongoTemplate
        ▼
[ MongoDB Atlas ]         ──► users, events, registrations collections + indexes
```

- **Constructor-based dependency injection** across all Spring components.
- **Strict DTO boundary:** Database `@Document` classes are never returned directly by controllers.

---

## Package Structure

```text
backend/src/main/java/com/eventregistration/
├── EventRegistrationApplication.java
├── config/
│   ├── MongoConfig.java                # @EnableMongoAuditing & MongoTransactionManager
│   ├── OpenApiConfig.java              # OpenAPI 3 metadata & Bearer JWT scheme
│   ├── PasswordEncoderConfig.java      # BCryptPasswordEncoder bean
│   └── SecurityConfig.java             # Stateless JWT SecurityFilterChain & RBAC rules
├── controller/
│   ├── AuthController.java
│   ├── EventController.java
│   ├── OrganizerController.java
│   └── RegistrationController.java
├── dto/
│   ├── request/
│   │   ├── CreateEventRequest.java
│   │   ├── LoginRequest.java
│   │   ├── RegisterRequest.java
│   │   └── UpdateEventRequest.java
│   └── response/
│       ├── AuthResponse.java
│       ├── ErrorResponse.java
│       ├── EventResponse.java
│       ├── OrganizerDashboardResponse.java
│       ├── RegistrationResponse.java
│       └── UserResponse.java
├── exception/
│   ├── BadRequestException.java
│   ├── ConflictException.java
│   ├── DatabaseOperationException.java
│   ├── DuplicateResourceException.java
│   ├── ForbiddenOperationException.java
│   ├── GlobalExceptionHandler.java     # @RestControllerAdvice
│   ├── InvalidCredentialsException.java
│   ├── InvalidTokenException.java
│   └── ResourceNotFoundException.java
├── model/
│   ├── Event.java
│   ├── EventStatus.java                # UPCOMING, OPEN, FULL, CANCELLED, COMPLETED
│   ├── Registration.java
│   ├── RegistrationStatus.java         # CONFIRMED, CANCELLED
│   ├── Role.java                       # USER, ORGANIZER
│   └── User.java
├── repository/
│   ├── EventRepository.java
│   ├── RegistrationRepository.java
│   └── UserRepository.java
├── security/
│   ├── CustomUserDetails.java
│   ├── CustomUserDetailsService.java
│   ├── JwtAuthenticationFilter.java
│   ├── JwtService.java
│   ├── RestAccessDeniedHandler.java
│   └── RestAuthenticationEntryPoint.java
├── service/
│   ├── AuthService.java
│   ├── EventService.java
│   ├── OrganizerService.java
│   └── RegistrationService.java
├── util/
│   └── SecurityUtils.java
└── validation/
    ├── PasswordMatches.java
    └── PasswordMatchesValidator.java
```

---

## MongoDB Collections & Indexes

### 1. `users`
| Field | Type | Notes |
| :--- | :--- | :--- |
| `id` | `String` (`@Id`) | MongoDB ObjectId string |
| `name` | `String` | User full name |
| `email` | `String` | Lowercased/trimmed, **unique index** |
| `password` | `String` | BCrypt hash (never plain text) |
| `role` | `Role` | `USER` or `ORGANIZER` |
| `createdAt` / `updatedAt` | `Instant` | Managed by Spring Data MongoDB auditing |

### 2. `events`
| Field | Type | Notes |
| :--- | :--- | :--- |
| `id` | `String` (`@Id`) | MongoDB ObjectId string |
| `eventName` | `String` | 3–150 characters |
| `description` | `String` | 5–2000 characters |
| `eventDate` | `LocalDate` | Indexed |
| `eventTime` | `LocalTime` | Event start time |
| `venue` | `String` | Location/venue |
| `maximumCapacity` | `int` | `>= 1` |
| `currentRegistrations` | `int` | Initialized to `0` |
| `availableSeats` | `int` | Initialized to `maximumCapacity` |
| `status` | `EventStatus` | Defaults to `OPEN`; auto-transitions to `FULL` at 0 seats |
| `organizerId` | `String` | Indexed reference to organizer `User.id` |
| `createdAt` / `updatedAt` | `Instant` | Managed by auditing |

### 3. `registrations`
| Field | Type | Notes |
| :--- | :--- | :--- |
| `id` | `String` (`@Id`) | MongoDB ObjectId string |
| `userId` | `String` | Indexed reference to `User.id` |
| `eventId` | `String` | Indexed reference to `Event.id` |
| `registrationDate` | `Instant` | Timestamp of registration |
| `registrationStatus` | `RegistrationStatus` | `CONFIRMED` or `CANCELLED` |
| `createdAt` / `updatedAt` | `Instant` | Managed by auditing |

### Database Indexes
Indexes are automatically created on startup (`spring.data.mongodb.auto-index-creation: true`):
- `users`: Unique index on `{ email: 1 }`.
- `events`: Compound index `idx_event_status_date` on `{ status: 1, eventDate: 1 }`, plus single-field indexes on `eventDate`, `status`, and `organizerId`.
- `registrations`: **Unique compound index `idx_user_event_unique` on `{ userId: 1, eventId: 1 }`** preventing duplicate registrations at the database layer, plus indexes on `userId` and `eventId`.

---

## Authentication Flow & Authorization Roles

### Authentication Flow
1. **Register (`POST /api/auth/register`):**
   - Validates `name`, `email`, `password` (min 8 chars), and matching `confirmPassword` via `@PasswordMatches`.
   - Enforces the `ORGANIZER` role policy: public signup defaults to `USER`. Requesting `role: "ORGANIZER"` is rejected with `403 Forbidden` unless a valid secret matching `ORGANIZER_INVITE_CODE` is supplied via the `X-Organizer-Secret` header or `inviteCode` field.
   - Hashes the password with `BCryptPasswordEncoder`, persists to `users`, and returns a signed HS256 JWT (`AuthResponse`).
2. **Login (`POST /api/auth/login`):**
   - Verifies email + password through `AuthenticationManager`, returning a signed JWT (`Bearer`, `expiresInMs`, `user`).
3. **Request Verification:**
   - `JwtAuthenticationFilter` parses `Authorization: Bearer <token>`, validates signature & expiration via `JwtService`, loads `CustomUserDetails`, and populates `SecurityContextHolder`. Invalid/expired tokens return `401 Unauthorized` JSON.

### Authorization Roles
| Role | Capabilities |
| :--- | :--- |
| **Public (Unauthenticated)** | Register, Login, `GET /api/events`, `GET /api/events/{id}`, Swagger UI & OpenAPI spec |
| **`USER`** | Register for open events (`POST /api/registrations/{eventId}`), view own registration history & status (`GET /api/registrations/my`) |
| **`ORGANIZER`** | Create events (`POST /api/events`), update own events (`PUT /api/events/{id}`), delete own events when 0 active registrations exist (`DELETE /api/events/{id}`), view own events (`GET /api/organizer/events`), dashboard (`GET /api/organizer/dashboard`), and attendee lists for own events (`GET /api/registrations/event/{eventId}`, `GET /api/organizer/events/{eventId}/registrations`) |

---

## Critical Capacity Enforcement Strategy

Registration concurrency is protected by three layered guarantees in `RegistrationService`:
1. **Transaction Boundary & Retry:** Executes inside `TransactionTemplate` backed by `MongoTransactionManager`, with bounded jittered retries on transient MongoDB `TransientTransactionError` / `WriteConflict` (code 112) errors under heavy parallel load.
2. **Atomic Conditional Seat Reservation (`MongoTemplate.findAndModify`):**
   - Matches `_id == eventId`, `status == OPEN`, `availableSeats > 0`, and `$expr: { $lt: ["$currentRegistrations", "$maximumCapacity"] }`.
   - Executes an atomic MongoDB update pipeline that increments `currentRegistrations` by `1`, decrements `availableSeats` by `1`, and automatically sets `status = FULL` in the exact same atomic operation when `availableSeats` reaches `0`.
   - If the query fails to match, the event is inspected to return `404 Not Found` (missing) or `409 Conflict` (`FULL`, `CANCELLED`, `COMPLETED`, `UPCOMING`).
3. **Database Unique Index + Rollback:** Inserts the `Registration` document inside the same transaction. If the unique compound index `{ userId: 1, eventId: 1 }` raises `DuplicateKeyException`, the transaction rolls back the seat increment cleanly and returns `409 Conflict`.

---

## REST API Endpoints

### Authentication
| Method | Endpoint | Auth | Description | Status Codes |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/auth/register` | Public | Register `USER` (or `ORGANIZER` with `X-Organizer-Secret` / `inviteCode`) | `201`, `400`, `403`, `409` |
| `POST` | `/api/auth/login` | Public | Authenticate user and receive JWT | `200`, `400`, `401` |

### Events
| Method | Endpoint | Auth | Description | Status Codes |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/events` | Public | List events (optional `?status=OPEN`) with live `availableSeats` | `200`, `400` |
| `GET` | `/api/events/{id}` | Public | View single event details | `200`, `404` |
| `POST` | `/api/events` | `ORGANIZER` | Create a new event (defaults to `OPEN`) | `201`, `400`, `401`, `403` |
| `PUT` | `/api/events/{id}` | `ORGANIZER` (Owner) | Update event details/capacity/status (blocks `maximumCapacity < currentRegistrations`) | `200`, `400`, `401`, `403`, `404` |
| `DELETE` | `/api/events/{id}` | `ORGANIZER` (Owner) | Delete event only when 0 active registrations exist (`409` otherwise) | `204`, `401`, `403`, `404`, `409` |

### Registrations & Organizer
| Method | Endpoint | Auth | Description | Status Codes |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/registrations/{eventId}` | `USER` | Register current user for an open event | `201`, `401`, `403`, `404`, `409` |
| `GET` | `/api/registrations/my` | `USER` | View authenticated user's registrations and status | `200`, `401`, `403` |
| `GET` | `/api/registrations/event/{eventId}` | `ORGANIZER` (Owner) | View all registrations for an owned event | `200`, `401`, `403`, `404` |
| `GET` | `/api/organizer/events` | `ORGANIZER` | View all events created by the organizer | `200`, `401`, `403` |
| `GET` | `/api/organizer/dashboard` | `ORGANIZER` | View organizer summary metrics | `200`, `401`, `403` |
| `GET` | `/api/organizer/events/{eventId}/registrations` | `ORGANIZER` (Owner) | View registrations for an owned event | `200`, `401`, `403`, `404` |

---

## Swagger / OpenAPI Documentation

Once the application is running locally:
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON Spec:** `http://localhost:8080/v3/api-docs`

To test protected endpoints directly in Swagger UI:
1. Execute `POST /api/auth/login` (or `/api/auth/register`) and copy `accessToken`.
2. Click the **Authorize** button at the top right of Swagger UI.
3. Paste the token into the `bearerAuth` HTTP Bearer field and click **Authorize**.

---

## Prerequisites & Java Installation

- **Java Development Kit (JDK) 21**
  - Verify installation: `java -version` (must report Java 21.x).
  - macOS (Homebrew): `brew install openjdk@21`
- **Apache Maven 3.9+**
  - Verify installation: `mvn -version`
  - macOS (Homebrew): `brew install maven`
- **MongoDB Atlas** free or dedicated cluster (`M0` replica set or higher, supporting multi-document transactions).

---

## MongoDB Atlas Configuration

1. **Cluster:** Create or open an Atlas cluster (e.g., `Cluster0`, replica set enabled).
2. **Database User:** In **Security → Database Access**, add a SCRAM password user (e.g., `event_reg_backend`) with `readWrite` privilege on `event_registration_db` (or `readWriteAnyDatabase`).
3. **Network Access:** In **Security → Network Access → IP Access List**, add your local IP address (or `0.0.0.0/0` for development) and wait for status **Active**.
4. **Connection URI:** Click **Connect → Drivers (Java)** and copy the `mongodb+srv://` URI.
5. **Database Name:** Set `MONGODB_DATABASE=event_registration_db` (Atlas creates the database and collections automatically on startup/first write).

---

## Environment Variables

Configure these environment variables before starting the application (see [.env.example](.env.example); Spring Boot does **not** load `.env` automatically unless exported into your shell):

| Variable | Required | Default | Description |
| :--- | :--- | :--- | :--- |
| `MONGODB_URI` | Yes | — | MongoDB Atlas SRV connection string |
| `MONGODB_DATABASE` | No | `event_registration_db` | Target MongoDB database name |
| `JWT_SECRET` | Yes | — | Secret signing key (>= 32 bytes; generate with `openssl rand -base64 32`) |
| `JWT_EXPIRATION_MS` | No | `86400000` | JWT validity duration in milliseconds (24h default) |
| `ORGANIZER_INVITE_CODE` | Required for `ORGANIZER` signup | `""` | Secret required in `X-Organizer-Secret` header or `inviteCode` body field when registering as `ORGANIZER` |
| `SERVER_PORT` | No | `8080` | HTTP server port |

---

## Maven Commands & Running Locally

1. **Navigate to the backend folder, create and export your environment file (never commit `.env`):**
   ```bash
   cd backend
   cp .env.example .env
   # Edit .env with your MongoDB Atlas URI, JWT_SECRET, and ORGANIZER_INVITE_CODE
   set -a; source .env; set +a
   ```
2. **Compile the project:**
   ```bash
   mvn clean compile
   ```
3. **Package the application JAR:**
   ```bash
   mvn clean package -DskipTests
   ```
4. **Run the Spring Boot backend:**
   ```bash
   mvn spring-boot:run
   ```
   The API starts on `http://localhost:8080` (or `${SERVER_PORT}`).

---

## Running Tests

- **Run unit tests only (no database network access required):**
  ```bash
  cd backend
  mvn test -Dtest="com/eventregistration/unit/*Test,EventRegistrationApplicationTests"
  ```
- **Run the complete test suite (unit + live MongoDB Atlas + end-to-end MockMvc + concurrency stress tests):**
  ```bash
  cd backend
  set -a; source .env; set +a
  mvn clean test
  ```
  > Integration tests in `com.eventregistration.integration.*` are enabled automatically when `MONGODB_URI` is present in the environment.

---

## Testing APIs with Postman

1. **Register an `ORGANIZER`:**
   - `POST http://localhost:8080/api/auth/register`
   - Header: `X-Organizer-Secret: <your-ORGANIZER_INVITE_CODE>`
   - Body (JSON):
     ```json
     {
       "name": "Organizer One",
       "email": "organizer@example.com",
       "password": "Password123!",
       "confirmPassword": "Password123!",
       "role": "ORGANIZER"
     }
     ```
   - Save the returned `accessToken` as `{{organizerToken}}`.
2. **Create an Event (Organizer):**
   - `POST http://localhost:8080/api/events`
   - Authorization: Bearer Token `{{organizerToken}}`
   - Body (JSON):
     ```json
     {
       "eventName": "Spring Boot Concurrency Workshop",
       "description": "Hands-on backend workshop",
       "eventDate": "2027-01-15",
       "eventTime": "10:00:00",
       "venue": "Main Auditorium",
       "maximumCapacity": 2
     }
     ```
   - Save the returned `id` as `{{eventId}}`.
3. **Register & Login as a `USER`:**
   - `POST http://localhost:8080/api/auth/register` (with `"role": "USER"`, no organizer secret needed).
   - Save `accessToken` as `{{userToken}}`.
4. **Register for the Event (User):**
   - `POST http://localhost:8080/api/registrations/{{eventId}}`
   - Authorization: Bearer Token `{{userToken}}`
   - Verify `201 Created` (`registrationStatus: "CONFIRMED"`).
   - Repeating the same request returns `409 Conflict` (duplicate prevention).
5. **Verify Capacity Enforcement:**
   - Register a second `USER` and book the final seat → `GET http://localhost:8080/api/events/{{eventId}}` now shows `currentRegistrations: 2`, `availableSeats: 0`, `status: "FULL"`.
   - Attempting a 3rd user registration returns `409 Conflict`.
6. **Check Registration Status & Organizer Overview:**
   - User: `GET http://localhost:8080/api/registrations/my` (`Bearer {{userToken}}`).
   - Organizer: `GET http://localhost:8080/api/organizer/dashboard` and `GET http://localhost:8080/api/registrations/event/{{eventId}}` (`Bearer {{organizerToken}}`).

---

### Live Deployment Links
- **Live Frontend (Vercel):** https://event-registration-management-syste-mu.vercel.app
- **Live Backend (Render):** https://event-registration-management-system-314t.onrender.com
- **Swagger UI:** https://event-registration-management-system-314t.onrender.com/swagger-ui.html

---

## Frontend Setup (React + Vite)

```bash
cd frontend
cp .env.example .env
npm install
npm run dev
```

The frontend runs on `http://localhost:5173` and connects to `VITE_API_BASE_URL` (configured to `https://event-registration-management-system-314t.onrender.com` by default).

---

## Git Branching Strategy

This repository follows a 5-branch workflow:

| Branch | Purpose |
| :--- | :--- |
| `main` | Stable, verified production-ready backend code |
| `development` | Integration and pre-release testing |
| `features` | New feature development |
| `bug-fix` | Functional bug fixes |
| `error-fix` | Compilation, runtime, dependency, and configuration fixes |

**Workflow:**
- `features` → `development` → `main`
- `bug-fix` → `development` → `main`
- `error-fix` → `development` → `main`
