# BugAssist: A Smart Bug Tracking and Reporting Tool with Quality Scoring

**MSc Individual Project (CO7201)**
**Student: dk375**

## What this project is

BugAssist is a web application I built for reporting, sorting and tracking software bugs. I chose this project because most bug reports are poor in practice: they are vague ("it doesn't work"), they miss the steps needed to reproduce the problem, or they repeat a report that already exists. On top of that, the tools teams normally use do not check whether a report is actually good enough to act on, and they do not explain how they decide a bug's priority or whether it is a duplicate.

My application tries to fix this in two ways. First, it guides the person through a structured form and gives every report a live quality score out of 100, with a checklist that shows exactly what is missing, so the report is improved before it is even submitted. Second, it does the triage (quality, priority, and finding duplicates) using clear rules that always show the reason for each decision, instead of hiding behind a black box.

Everything a user sees is limited to their role and the projects they belong to, and sign-in is protected with hashed passwords, email verification and a two-factor code. Two optional data-driven parts (a trained Naive Bayes priority model and a free local language model that only rephrases text) sit on top of the rules but never make a triage decision on their own.

## Main features

- A structured report form with a live 0 to 100 quality score and a check that blocks incomplete reports.
- Priority classification that lists the reasons for the level it assigns.
- Duplicate detection that explains why two reports look the same or different.
- Role-based access (Reporter, Developer, Project Manager, Admin), with each user limited to their own projects.
- Secure sign-in: hashed passwords, email verification, and two-factor login with one-time codes.
- A dashboard and role-scoped analytics, comments, a per-bug activity trail, a Kanban board, and a built-in Bug Report Helper.

## Requirements

I planned the project in three tiers. **Essential** are the must-have features that make a working system. **Desirable** are features that add real value to the triage workflow. **Optional** are research-style stretch goals that had to not weaken the explainable core. Here is the full list I set out to deliver.

### Essential requirements

| ID | Requirement |
|----|-------------|
| E1 | Secure registration and login with hashed passwords and email verification. |
| E2 | Role-based access control for Reporter, Developer, Project Manager and Admin. |
| E3 | Project creation and management by an administrator. |
| E4 | Every bug is reported against a specific project. |
| E5 | A structured report form capturing title, description, steps to reproduce, expected and actual results, category, severity, frequency, environment and logs. |
| E6 | A missing-information check that blocks submission when required fields are absent and prompts for recommended fields. |
| E7 | A transparent bug-report quality score (0 to 100) with a per-rule checklist. |
| E8 | Search, filtering and status management, with each user seeing only the reports they are permitted to see. |
| E9 | Comments on a bug for collaboration. |
| E10 | A dashboard summarising totals, open and resolved counts, priority distribution and average quality. |
| E11 | Attachment of screenshots or other evidence to a report. |
| E12 | Priority classification and duplicate detection to support triage. |

### Desirable requirements

| ID | Requirement |
|----|-------------|
| D1 | A per-bug activity trail. |
| D2 | Explainable priority that lists the reasons for the assigned level. |
| D3 | Automatic assignment of serious bugs to a suitable developer. |
| D4 | An adaptive reproducibility interview. |
| D5 | Contrastive duplicate triage that explains why two reports match. |
| D6 | Role-scoped analytics. |
| D7 | A Kanban board. |
| D8 | A Bug Report Helper assistant. |

### Optional requirements

| ID | Requirement |
|----|-------------|
| O1 | A trained machine-learning priority classifier evaluated against a baseline. |
| O2 | Optional semantic-embedding similarity for duplicate detection. |
| O3 | An optional large-language-model layer used only to phrase the assistant's answers. |

## Technology I used

- **Backend:** Java 21, Spring Boot, Spring Security (JWT), JPA/Hibernate, PostgreSQL (an in-memory H2 database is used for the demo profile).
- **Frontend:** React 18, Vite, Axios.
- **Testing:** JUnit 5, with 217 automated tests across the rule engines, security and the data-driven components.

## How to run it (quick version)

The full step-by-step instructions are in `bugassist-fullstack/README.md`. In short:

1. Start the backend first: in the `backend` folder run `mvn spring-boot:run` (needs Java 21 and PostgreSQL).
2. Then start the frontend: in the `frontend` folder run `npm install` (first time only) and `npm run dev`.
3. Open `http://localhost:5173` and sign in with one of the demo accounts below (they are also listed on the login screen).

## Demo accounts (seeded on the first backend run)

| Role | Email | Password |
|------|-------|----------|
| Admin | admin@bugassist.dev | admin123 |
| Developer | kai@bugassist.dev | dev123 |
| Reporter | priya@bugassist.dev | rep123 |

## The three areas of my own code (discussed in the report)

For the report I highlighted three areas of source code that are my own and show the core of my contribution:

1. `OtpService.verify` and `SecurityConfig` (backend) for the secure two-factor authentication and access rules.
2. `QualityScoreService.evaluate` (backend) for the explainable, reporter-aware quality scoring.
3. `NlpSupport` (backend) for the TF-IDF and cosine-similarity duplicate detection.

Each is shown with a screenshot and explained in the final report.
