# PrepForge

PrepForge is a full-stack application initialized with a Spring Boot backend, a React + Vite frontend, and placeholders for a Chrome extension and architecture documentation.

## Technology Stack

- **Backend:** Java 25 LTS, Spring Boot 4.x, Maven
- **Frontend:** React, Vite, JavaScript, Tailwind CSS
- **Database:** Neon PostgreSQL *(to be configured in a later step)*

## Repository Structure

```text
PrepForge/
├── backend/       # Spring Boot Maven application (Java 25)
├── frontend/      # React + Vite + Tailwind CSS application (JavaScript)
├── extension/     # Chrome extension (reserved for future implementation)
├── docs/          # Architecture and project documentation
├── .gitignore
├── .env.example
└── README.md
```

## Setup Instructions

### Prerequisites

- Java 25 LTS
- Maven (or use the included Maven Wrapper `./mvnw` / `mvnw.cmd`)
- Node.js & npm

### Backend

```bash
cd backend
./mvnw spring-boot:run
```

On Windows PowerShell:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

The backend runs on `http://localhost:8080` by default. Actuator health endpoint is available at `http://localhost:8080/actuator/health`.

### Frontend

```bash
cd frontend
npm install
npm run dev
```

The frontend development server runs on `http://localhost:5173` by default.
