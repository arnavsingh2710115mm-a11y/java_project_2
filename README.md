# Java-Based Online Quiz Platform

A role-based **Online Quiz Platform built with Java 17** for the GUVI / HCL / Galgotias University **Java GUI Based Projects Marking Rubric 1** (covering both **Review 1** and **Review 2**).

- **Review 1 (33 marks):** Java Swing Desktop GUI (`quiz.Main`), OOP role polymorphism, custom checked exceptions, Collections & Generics, Multithreading & Synchronization, JDBC CRUD with `PreparedStatement`, and atomic JDBC Transaction Management.
- **Review 2 (17 marks):** Standard `javax.servlet.http.HttpServlet` web portal (`src/quiz/servlet/`) with explicit Servlet lifecycle (`init`, `service`/`doGet`/`doPost`, `destroy`), HTML form handling, `HttpSession` management, `webapp/WEB-INF/web.xml`, clean Javadoc/formatting, and innovation features (Dashboard Quizzes-by-Category chart, Ranked Leaderboard & Per-Quiz Analytics, CSV Results Export, Quiz Search/Filter, and Live Servlet Lifecycle Monitor).

> **Verification status:** Verified with OpenJDK 17 (`javac 17`): **69/69** checks pass in `ProjectTest` (Review 1) and **23/23** checks pass in `Review2ServletTest` (Review 2).

## User Roles & Permissions

- **Administrator (`Admin`):** Manage users (create/update/delete), manage all quizzes, inspect and approve/reject pending quizzes, and view all attempt results.
- **Quiz Creator (`Creator`):** Create, edit, and delete own unused quizzes, submit drafts for approval, and view results for own quizzes.
- **Participant (`Participant`):** Browse and filter approved quizzes, take timed quiz attempts, view question-by-question reports with explanations, export own results to CSV, and view the leaderboard.

## Project Structure

```text
java_project_2/
├── src/quiz/                     # Review 1 core models, DAOs, JDBC, Swing GUI, AnalyticsDAO
│   └── servlet/                  # Review 2 javax.servlet HttpServlet classes + ServletContainer
├── webapp/WEB-INF/web.xml        # Standard Servlet 4.0 deployment descriptor
├── database/
│   ├── schema.sql                # Core tables: users, quizzes, questions, attempts, answers
│   └── web-schema.sql            # Active attempt & session tables used by WebStore / BaseServlet
├── lib/
│   ├── h2-2.3.232.jar            # Embedded H2 relational database driver
│   ├── postgresql-42.7.13.jar    # Optional PostgreSQL JDBC driver (when DATABASE_URL is set)
│   └── servlet-api-4.0.1.jar     # Standard javax.servlet-api 4.0.1 library
├── test/quiz/
│   ├── ProjectTest.java          # 69 automated Review 1 checks
│   └── Review2ServletTest.java   # 23 automated Review 2 Servlet checks
├── run.bat / run.sh              # Launch Review 1 Swing Desktop GUI
├── run-servlet.bat / .sh         # Compile & launch Review 2 Servlet Portal (http://localhost:8080)
├── build-war.bat                 # Package ROOT.war for Apache Tomcat 9 deployment
├── test.bat                      # Compile & run ProjectTest (69 checks)
├── test-review2.bat / .sh        # Compile & run Review2ServletTest (23 checks)
├── REVIEW1.md                    # Review 1 rubric-to-code mapping
├── REVIEW2.md                    # Review 2 rubric-to-code mapping & Tomcat guide
└── BEGINNER_GUIDE_REVIEW2.md     # Complete beginner walkthrough & viva Q&A
```

### Architecture Note on Removed vs. Kept Web Files

- **Removed duplicate web stack:** `src/quiz/WebServer.java` and the static `web/` folder were removed so the project uses one clean `javax.servlet` web stack.
- **Kept shared helpers:** `src/quiz/WebStore.java`, `src/quiz/Json.java`, and `database/web-schema.sql` remain because `QuizMaintenanceService`, `BaseServlet`, `DashboardServlet`, `QuizServlet`, `ResultServlet`, and `ProjectTest` depend on them for active-attempt locking, background expiry, and attempt report assembly.

## Requirements

- **Java JDK 17 or newer** (`java -version` and `javac -version` on PATH).
- No Maven, MySQL, or external Tomcat installation is required for local runs — H2 and `servlet-api-4.0.1.jar` are bundled in `lib/`.

## Running the Project

### 1. Review 2 Servlet Web Portal (Browser)

- **Windows:** Double-click `run-servlet.bat` (or `run-web.bat`).
- **Linux / macOS:** Run `sh run-servlet.sh`.
- Open **`http://localhost:8080`** in your browser.
- **Optional WAR packaging (`build-war.bat`):** Generates a standard `ROOT.war` with `WEB-INF/web.xml`, classes, and JDBC drivers. *(Live execution is verified on the embedded `ServletContainer`; live Apache Tomcat 9 deployment has not been executed here and should be tested on Tomcat if required.)*

### 2. Review 1 Swing Desktop Application

- **Windows:** Double-click `run.bat` (run `build.bat` first if you edited Java files).
- **Linux / macOS:** Run `sh run.sh`.
- Note: Do not run the desktop app and the web server at the same time against the same local H2 file (`data/quiz.mv.db`).

## Compiling & Running Automated Tests

Both test suites use isolated in-memory H2 databases and never touch `data/quiz.mv.db`.

### Windows (Command Prompt)

```bat
mkdir test-build
javac --release 17 -encoding UTF-8 -cp "lib/*" -d test-build src\quiz\*.java src\quiz\servlet\*.java test\quiz\ProjectTest.java test\quiz\Review2ServletTest.java
java -cp "test-build;lib/*" quiz.ProjectTest
java -cp "test-build;lib/*" quiz.Review2ServletTest
```

Or simply double-click **`test.bat`** (69 checks) and **`test-review2.bat`** (23 checks).

### Linux / macOS

```sh
mkdir -p test-build
javac --release 17 -encoding UTF-8 -cp 'lib/*' -d test-build src/quiz/*.java src/quiz/servlet/*.java test/quiz/ProjectTest.java test/quiz/Review2ServletTest.java
java -cp 'test-build:lib/*' quiz.ProjectTest
java -cp 'test-build:lib/*' quiz.Review2ServletTest
```

## Documentation

- **`REVIEW1.md`** — Exact mapping of all 6 Review 1 rubric criteria (33 marks).
- **`REVIEW2.md`** — Exact mapping of all 3 Review 2 rubric criteria (17 marks), Servlet/Tomcat architecture, and live demo script.
- **`BEGINNER_GUIDE_REVIEW2.md`** — Step-by-step beginner setup guide and top 8 viva questions with clear answers.
