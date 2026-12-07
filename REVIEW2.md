# Review 2 Checklist & Rubric Mapping (17 Marks)

This document maps the **Review 2 (Final Submission)** requirements from the **Java GUI Based Projects Marking Rubric 1** (GUVI / HCL / Galgotias University) directly to the code in this project. All Review 1 deliverables (Swing Desktop GUI, OOP, Collections/Generics, Multithreading, JDBC CRUD, and Transaction Management) remain intact and verified.

## Review 2 Rubric Mapping

| Requirement | Marks | Where it is implemented | How to demonstrate it |
| --- | ---: | --- | --- |
| **Servlet Implementation** (Servlet lifecycle, form handling, session management) | 10 | **`src/quiz/servlet/BaseServlet.java`**: Extends `javax.servlet.http.HttpServlet` and explicitly overrides `init(ServletConfig)`, `service(HttpServletRequest, HttpServletResponse)`, and `destroy()`. Manages `HttpSession` creation, 30-minute timeout (`setMaxInactiveInterval`), CSRF token validation, and flash messages.<br>**`AuthServlet.java`**: HTML `<form method="post">` login, registration, first-admin setup (`req.getParameter`), and logout via `session.invalidate()`.<br>**`DashboardServlet.java`**: Protected role dashboard with category breakdown chart + Admin User CRUD HTML forms (`/users`).<br>**`QuizServlet.java`**: Quiz CRUD, inspection, approval/rejection HTML forms using `DatabaseOperations<Quiz>` (`req.getParameter` / `req.getParameterValues`).<br>**`TakeQuizServlet.java`**: Timed quiz form storing synchronized `QuizSession` in `HttpSession` and scoring atomically via `ResultDAO`.<br>**`webapp/WEB-INF/web.xml`**: Standard Servlet 4.0 deployment descriptor mapping all 7 Servlets and `<session-config>`. | 1. Run `run-servlet.bat` and show the console printing `[Servlet Lifecycle] init() completed for ...` for all 7 Servlets.<br>2. Open `http://localhost:8080/dashboard` before signing in to show automatic redirect to `/login`.<br>3. Log in or register via HTML forms, open **Servlet Monitor** (`/lifecycle`) to show live `init()` timestamps, GET/POST `service()` counts, and active `HttpSession` ID/attributes.<br>4. Click **Logout** to show `session.invalidate()`, then stop the server (`Ctrl+C`) to show `[Servlet Lifecycle] destroy() completed`. |
| **Code Quality & Execution** (Coding standards, readability, output correctness) | 5 | Clean package separation (`quiz` models/DAOs/Swing GUI + `quiz.servlet` web tier). Standard 4-space Java formatting (one statement per line, meaningful variable names), Javadoc comments on every class and public method, try-with-resources for every JDBC resource, XSS HTML escaping (`HtmlTemplate.escapeHtml`), and CSRF token checks on POST forms.<br>**`test/quiz/ProjectTest.java`** (`test.bat`): **69** automated Review 1 checks.<br>**`test/quiz/Review2ServletTest.java`** (`test-review2.bat`): **23** automated Review 2 Servlet checks. | Run `test.bat` (69 checks) and `test-review2.bat` (23 checks) live to show all 92 automated checks passing with zero errors. Open `BaseServlet.java`, `AuthServlet.java`, `Json.java`, and `AnalyticsDAO.java` in VS Code to show clean formatting and Javadoc. |
| **Innovation / Extra Effort** (Extra features beyond minimum requirements) | 2 | 1. **Quizzes by Category Visual Chart** (`AnalyticsDAO.getQuizCountByCategory()`, `DashboardServlet.java` on `/dashboard`): Live horizontal bar chart showing quiz counts per category.<br>2. **Ranked Leaderboard & Per-Quiz Analytics** (`AnalyticsDAO.java`, `LeaderboardServlet.java` at `/leaderboard`): SQL aggregate queries computing Gold/Silver/Bronze rankings, average score, highest score, and pass rate (>= 60%), filterable by quiz.<br>3. **One-Click CSV Results Export** (`ResultServlet.java` at `/results/export`): Streams RFC-4180 escaped `.csv` reports scoped to the signed-in user's role.<br>4. **Live Servlet Lifecycle & Session Monitor** (`ServletLifecycleTracker.java`, `LifecycleServlet.java` at `/lifecycle`): Real-time view of Servlet lifecycle states, GET/POST counters, and session attributes.<br>5. **Search & Category Filtering** on `/quizzes`. | Show the **Quizzes by Category** chart on `/dashboard`, open `/leaderboard` to show medal rankings and pass-rate bars, click **Download CSV Report** on `/results`, and show `/lifecycle` live metrics. |

## Standard Servlets & Deployment Modes

All 7 web controllers in `src/quiz/servlet/` are standard **`javax.servlet.http.HttpServlet`** classes compiled against `lib/servlet-api-4.0.1.jar` and mapped in `webapp/WEB-INF/web.xml`.

1. **Embedded Servlet Runner (Verified — Recommended for demos):**
   - Double-click **`run-servlet.bat`** (Windows) or run `sh run-servlet.sh` (Linux/macOS).
   - Starts `quiz.servlet.ServletContainer` on `http://localhost:8080`, invokes `init(ServletConfig)` on all 7 Servlets, manages cookie-backed `HttpSession` objects, dispatches requests through `service()`/`doGet()`/`doPost()`, and calls `destroy()` on shutdown.
   - Live execution is verified end-to-end by `Review2ServletTest` (**23/23** checks passing).
2. **Optional Apache Tomcat 9 WAR Script (`build-war.bat` — Packaging Checked, Live Tomcat Untested):**
   - `build-war.bat` compiles the Servlet classes and packages `ROOT.war` with `WEB-INF/web.xml`, `WEB-INF/classes/` (including `database/schema.sql` and `database/web-schema.sql`), and `WEB-INF/lib/` (`h2-2.3.232.jar` and `postgresql-42.7.13.jar`).
   - **Verification note:** The WAR archive structure has been checked, **but live deployment on an external Apache Tomcat 9 server has not been run yet**. Test `ROOT.war` on Tomcat 9 yourself if your evaluator specifically requires Tomcat.

## Duplicate Web Stack Cleanup Notes

- **Removed:** `src/quiz/WebServer.java` and the `web/` static SPA directory were removed because nothing in the Review 2 Servlets, Swing GUI, `ProjectTest`, or `Review2ServletTest` depended on them.
- **Kept (with explanatory comments):** `src/quiz/WebStore.java`, `src/quiz/Json.java`, and `database/web-schema.sql` remain because `QuizMaintenanceService`, `BaseServlet`, `DashboardServlet`, `QuizServlet`, `ResultServlet`, and `ProjectTest` depend on them for active-attempt locking, background expiry, and detailed attempt reports.

## New & Enhanced Files for Review 2

| File | Responsibility |
| --- | --- |
| `src/quiz/servlet/BaseServlet.java` | Abstract `HttpServlet` base class implementing `init()`, `service()`, `destroy()`, `HttpSession`, flash messages, and CSRF protection |
| `src/quiz/servlet/AuthServlet.java` | Login, registration, initial admin setup, and `session.invalidate()` logout |
| `src/quiz/servlet/DashboardServlet.java` | Role-based KPI dashboard, Quizzes-by-Category visual chart, and Admin User CRUD forms |
| `src/quiz/servlet/QuizServlet.java` | Quiz listing, search/category filter, create/edit question forms, inspect, and approve/reject workflow |
| `src/quiz/servlet/TakeQuizServlet.java` | Timed participant quiz attempts tracked inside `HttpSession` via `QuizSession` |
| `src/quiz/servlet/ResultServlet.java` | Role-scoped attempt table, detailed answer review, and CSV export (`/results/export`) |
| `src/quiz/servlet/LeaderboardServlet.java` | Ranked leaderboard and per-quiz analytics (`/leaderboard`) |
| `src/quiz/servlet/LifecycleServlet.java` | Live Servlet lifecycle and `HttpSession` inspector (`/lifecycle`) |
| `src/quiz/servlet/ServletLifecycleTracker.java` | Thread-safe lifecycle metrics and event log registry |
| `src/quiz/servlet/HtmlTemplate.java` | Clean responsive HTML5/CSS renderer with XSS protection |
| `src/quiz/servlet/ServletContainer.java` | Zero-setup embedded Servlet 4.0 runner (lifecycle, routing, background maintenance) |
| `src/quiz/servlet/ServletHttpAdapter.java` | Package-private HTTP/session proxy adapter supporting `ServletContainer` |
| `src/quiz/AnalyticsDAO.java` | JDBC aggregate queries for leaderboard, quiz pass rates, dashboard KPIs, and category counts |
| `webapp/WEB-INF/web.xml` | Standard Servlet 4.0 deployment descriptor for Apache Tomcat 9 |
| `test/quiz/Review2ServletTest.java` | End-to-end automated verification suite (23 checks) for all Review 2 features |
| `lib/servlet-api-4.0.1.jar` | Standard `javax.servlet-api` 4.0.1 library |
| `run-servlet.bat` / `run-servlet.sh` | One-click compile and launch script for the Review 2 Servlet Portal |
| `test-review2.bat` / `test-review2.sh` | One-click automated test runner for Review 2 (23 checks) |
| `build-war.bat` | Packages standard `ROOT.war` for Apache Tomcat 9 |

## Quick 5-Minute Live Presentation Route

1. **Run Automated Tests**: Double-click `test.bat` (69 Review 1 checks) and `test-review2.bat` (23 Review 2 checks).
2. **Start Servlet Portal**: Double-click `run-servlet.bat`. Point out `[Servlet Lifecycle] init() completed` in the console.
3. **Demonstrate Session Protection**: Visit `http://localhost:8080/dashboard` before signing in to show redirect to `/login`.
4. **Full End-to-End Flow**:
   - Sign in as **Creator** (or Admin), open `/quiz/create`, create a 2-question quiz, and submit it for approval.
   - Sign in as **Admin**, open `/quiz/inspect`, approve the quiz, and show `/users` CRUD.
   - Sign in as **Participant**, take the quiz at `/take-quiz`, submit answers, and view the graded report.
5. **Show Innovation Features**:
   - Show the **Quizzes by Category** visual bar chart on `/dashboard`.
   - Click **Download CSV Report** on `/results`.
   - Open **Leaderboard** (`/leaderboard`) to show Gold/Silver/Bronze rankings and pass-rate analytics.
   - Open **Servlet Monitor** (`/lifecycle`) to show live `init()`, `GET`/`POST` counts, and `HttpSession` details.
6. **Demonstrate Logout & Destroy**: Click **Logout** (`session.invalidate()`), then press `Ctrl+C` in the terminal to show `[Servlet Lifecycle] destroy() completed`.
