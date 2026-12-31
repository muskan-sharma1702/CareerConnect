# CareerConnect

CareerConnect is a full-stack career and recruitment platform designed to connect students with recruiters and simplify the placement process through a centralized digital system.

## Project Objectives

- Simplify job searching and recruitment.
- Connect students with verified recruiters.
- Provide resume analysis and ATS compatibility feedback.
- Streamline application tracking and candidate screening.
- Enable administrators to monitor recruitment activities.

## Key Features

### Student Dashboard

- Student registration and OTP verification
- Profile completion tracking
- Recommended jobs and internships
- Resume and certification uploads
- Rule-based ATS score and feedback
- Application status tracking
- Interview scheduling and notifications
- Account management

### Recruiter Dashboard

- Job posting and management
- Candidate screening and profile analysis
- Stage-wise hiring pipeline
- Applicant tracking system
- Recruitment statistics and analytics
- Interview scheduling and messaging
- Public recruitment announcements
- Company verification and simulated payments

### Admin Dashboard

- Student and recruiter management
- Recruiter verification
- Job and announcement approvals
- Payment and transaction monitoring
- Complaints and support management
- Reports and analytics
- Platform administration

## Technology Stack

| Technology | Purpose |
|---|---|
| HTML5 | Page structure |
| CSS3 | Styling and responsive design |
| JavaScript | Frontend functionality |
| Java | Backend programming |
| Spring Boot | Backend framework |
| Spring Security | Authentication and authorization |
| REST API | Frontend-backend communication |
| Spring Data JPA | Database operations |
| Hibernate | Object-relational mapping |
| MySQL | Database management |
| Apache PDFBox | Resume text extraction |
| Maven | Build and dependency management |
| Git and GitHub | Version control |

## System Architecture

```mermaid
flowchart TD
    A[HTML, CSS, JavaScript] --> B[REST API]
    B --> C[Spring Security]
    C --> D[Controllers]
    D --> E[Service Layer]
    E --> F[Repository Layer]
    F --> G[(MySQL Database)]
```

## Project Structure

```text
CareerConnect/
├── database/
├── docs/
├── scripts/
├── src/
│   ├── main/
│   │   ├── java/
│   │   └── resources/
│   │       ├── static/
│   │       └── application.properties
│   └── test/
├── .gitignore
├── pom.xml
└── README.md
```

## Security Features

- Role-based access control
- Password hashing using BCrypt
- Session-based authentication
- CSRF protection
- Server-side input validation
- Restricted access to private documents
- Duplicate application prevention
- Administrator-controlled recruiter verification

## Installation and Setup

### Prerequisites

- JDK 21 or above
- Maven
- MySQL Server 8
- Git

### Clone the Repository

```bash
git clone https://github.com/muskan-sharma1702/CareerConnect.git
cd CareerConnect
```

### Database Setup

Execute the following SQL files in order:

1. database/schema.sql
2. database/student-dashboard.sql
3. database/recruiter-workspace.sql
4. database/admin-workspace.sql

Configure your database credentials using environment
variables DB_URL, DB_USERNAME and DB_PASSWORD.

Use ADMIN_EMAIL and ADMIN_PASSWORD for initial
administrator setup.

### Run the Application

```bash
mvn spring-boot:run
```

Open the application at:

http://localhost:8080

## Testing

The project includes testing for:

- Authentication and authorization
- Student registration
- Job posting and approval
- Application tracking
- Resume analysis
- Database operations
- Recruiter and administrator workflows

Run Java tests using:

```bash
mvn test
```

## Current Limitations

- OTP verification uses a local demonstration mechanism.
- Payment functionality is simulated.
- ATS analysis uses a rule-based scoring system.
- The application is currently configured for local execution.

## Future Enhancements

- AI-powered career recommendations
- Real-time email and SMS notifications
- Payment gateway integration
- Advanced resume analysis
- Cloud deployment
- Mobile application
- External calendar integration

## Project Status

Functional full-stack project with dedicated Student,
Recruiter and Administrator dashboards.

---

CareerConnect — Connecting Talent with Opportunities.