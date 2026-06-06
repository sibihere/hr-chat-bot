# HR Chatbot

HR Management Chatbot with RAG and Tool Calling using Spring AI.

## Features

- **AI-powered HR Chat** — Ask questions about leave policy, code of conduct, compensation, WFH policy, and more
- **Employee Self-Service** — Query leave balances, salary breakdown, personal info, and leave history
- **Leave Management** — Apply for and cancel leave through natural conversation
- **RAG on Policy Documents** — Upload PDF policy documents and get answers grounded in your org's policies
- **Document Management** — Upload, list, and delete HR policy PDFs via admin API
- **Conversation Memory** — Chat history persists across sessions (JDBC-backed)
- **Tool Calling** — 5 tool definitions the LLM can invoke (employee info, leave balance, salary, leave apply/cancel)

## Architecture

```
User ──► ChatController ──► ChatClient ──► EnhancedRagAdvisor ──► RetrievalService ──► PgVector
                                        │                       └── Similarity search
                                        ├── HrToolsService ──► PostgreSQL (employees, leaves, salary)
                                        └── MessageChatMemoryAdvisor ──► chat_memory table
```

### RAG Pipeline

1. **Ingestion:** Upload PDF → `PagePdfDocumentReader` → `RecursiveTextSplitter` (600 token chunks) → Gemini embeddings (1536d) → stored in `vector_store` (pgvector, HNSW index)
2. **Retrieval:** User query → similarity search (`topK=10`, threshold 0.55) → context extracted
3. **Generation:** Query + retrieved context + system prompt + conversation memory → LM Studio LLM → response

## Tech Stack

- **Java 21**, **Spring Boot 3.5.12**, **Spring AI 1.1.7**
- **PostgreSQL** (Aiven Cloud) with **PgVector** for vector storage
- **Google Gemini** API for text embeddings
- **LM Studio** (OpenAI-compatible, local) for chat inference (model: `google/gemma-4-12b-qat`)
- **Spring AI @Tool** annotations for tool calling
- **JPA/Hibernate** for employee, leave, and salary data

## API Endpoints

### Chat

| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/api/v1/chat/message` | Send a chat message. Body: `{ conversationId?, employeeId, message }` |
| `DELETE` | `/api/v1/chat/history/{conversationId}` | Clear conversation history |

### Admin — Document Management

| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/api/v1/admin/documents/upload` | Upload a PDF policy document (multipart: `file` + `documentType`) |
| `GET` | `/api/v1/admin/documents` | List all uploaded documents |
| `DELETE` | `/api/v1/admin/documents/{documentId}` | Delete a document and its embeddings |

### Swagger

- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI docs: `http://localhost:8080/api-docs`

## Database Schema

| Table | Description |
|-------|-------------|
| `employees` | Employee master data (code, name, email, department, designation, manager) |
| `leave_balances` | Leave allocations by type and year (casual, sick, earned, maternity, paternity) |
| `leave_applications` | Leave requests (type, dates, status: PENDING/APPROVED/REJECTED/CANCELLED) |
| `salary_components` | Salary breakdown (basic, HRA, DA, TA, etc.) |
| `documents` | Uploaded PDF document metadata |
| `vector_store` | Document embeddings (pgvector, managed by Spring AI) |
| `chat_memory` | Conversation history (managed by Spring AI) |

### Seed Data

4 employees with leave balances for 2024 (casual, sick, earned, maternity, paternity) and salary components are preloaded on startup.

## Tools (Function Calling)

The LLM can invoke these tools via `HrToolsService`:

| Tool | Description |
|------|-------------|
| `getEmployeeInfo` | Fetch employee name, email, department, designation |
| `getLeaveBalance` | Get current leave balances for the year |
| `getSalaryBreakdown` | Get salary component details (basic, HRA, etc.) |
| `getLeaveApplications` | View leave history, optionally filtered by status |
| `applyLeave` | Apply for leave (validates balance, dates, overlap, year boundary, weekends) |
| `cancelLeave` | Cancel a pending/approved leave and restore balance |

## Prerequisites

- Java 21+
- Maven (or use `./mvnw`)
- PostgreSQL instance with pgvector extension (e.g. Aiven Cloud)
- Google Gemini API key
- [LM Studio](https://lmstudio.ai/) running locally on port 1234 with a compatible model

## Configuration

Set these environment variables (or pass as `-D` JVM args):

| Variable | Description |
|----------|-------------|
| `db_host` | PostgreSQL host |
| `db_user` | Database username |
| `db_password` | Database password |
| `gemini_api_key` | Google Gemini API key for embeddings |

Application defaults (can be overridden in `application.yml`):

| Property | Default | Description |
|----------|---------|-------------|
| `server.port` | 8080 | Web server port |
| `spring.ai.openai.base-url` | `http://localhost:1234` | LM Studio endpoint |
| `document.storage.path` | `./uploads` | PDF upload directory |

## Running

```bash
./mvnw spring-boot:run
```

Open `http://localhost:8080` in your browser.

## Testing

```bash
./mvnw test
```

- `HrToolsServiceTest` — Unit tests for leave validation logic (year boundary, past dates, weekends, overlap, cancellation)
- `RagEvaluationTest` — Integration test evaluating RAG accuracy against a dataset of 40+ HR policy questions, measuring retrieval relevance and LLM faithfulness

## Project Structure

```
├── docs/                         # HR policy PDFs (leave, code of conduct, compensation, resignation, WFH)
├── src/main/java/com/company/hrbot/
│   ├── config/                   # Spring AI config, custom RAG advisor
│   ├── controller/               # REST endpoints (chat, admin)
│   ├── dto/                      # Request/response records
│   ├── model/                    # JPA entities
│   ├── repository/               # Spring Data JPA repositories
│   ├── service/                  # Tools service, document service, retrieval service
│   └── util/                     # Recursive text splitter
└── src/main/resources/
    ├── application.yml           # App configuration
    ├── schema.sql                # Database DDL
    ├── data.sql                  # Seed data
    ├── prompts/system-prompt.st  # LLM system prompt template
    └── static/index.html         # Single-page chat UI
```
