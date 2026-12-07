# Complete Beginner's Step-by-Step Guide (Review 2)

Welcome! This guide walks you through **every single step** to run, test, understand, and present your enhanced Java Quiz Platform for **Review 2** — even if you have never worked with Java Servlets before.

---

## What Changed Between Review 1 and Review 2?

- **Review 1 (Already Completed — 33 marks):** You had a Java Swing Desktop App (`run.bat`) with OOP, Collections/Generics, Multithreading, and JDBC/H2 Database (verified by **69** checks in `ProjectTest.java`).
- **Review 2 (Final Submission — 17 marks):** Your marking rubric asks for:
  1. **Servlet Implementation (10 marks):** Real `javax.servlet.http.HttpServlet` lifecycle (`init()`, `service()`/`doGet()`/`doPost()`, `destroy()`), HTML Form Handling, and `HttpSession` Management.
  2. **Code Quality & Execution (5 marks):** Clean standard Java formatting (one statement per line, 4-space indentation), Javadoc on every class and public method, and verified test output (**69** Review 1 checks + **23** Review 2 Servlet checks).
  3. **Innovation / Extra Effort (2 marks):** Extra features beyond the minimum: **Quizzes by Category Chart** on the Dashboard, **Ranked Leaderboard & Per-Quiz Analytics**, **One-Click CSV Results Export**, **Quiz Search & Category Filter**, and a **Live Servlet Lifecycle Monitor**.

The duplicate low-level `WebServer.java` and static `web/` SPA folder were removed so the project has one clean Servlet web stack, while shared persistence helpers (`WebStore.java`, `Json.java`, `database/web-schema.sql`) remain because the Servlets, background maintenance service, and Review 1 tests rely on them. No test database file is bundled in the ZIP — a clean `data/quiz.mv.db` is created automatically on your first launch.

---

## Step 1: Extract the Project Folder

1. Right-click the downloaded ZIP file and click **Extract All...**.
2. Extract it to an easy folder like `C:\Users\<YourName>\Desktop\Java_Review02_Enhanced`.
3. Open the extracted `java_project_2` folder.
   - **Important:** Always run files from the extracted folder, never from inside the ZIP preview.

---

## Step 2: Check That Java JDK 17 (or Newer) Is Installed

1. Press the **Windows key**, type `cmd`, and press **Enter** to open Command Prompt.
2. Run these two commands:
   ```bat
   java -version
   javac -version
   ```
3. Both should show version `17` or higher (for example `17.0.x` or `21.0.x`).
4. **If `javac` says "not recognized":**
   - Download **Eclipse Temurin JDK 17 (Windows x64 .msi installer)** from https://adoptium.net/.
   - Run the installer and make sure **"Add to PATH"** and **"Set JAVA_HOME"** are enabled.
   - Close and reopen Command Prompt, then check `javac -version` again.

---

## Step 3: Run Both Automated Test Suites (1-Click Verification!)

Before opening the browser, verify everything compiles and passes all automated checks:

1. Double-click **`test.bat`** inside `java_project_2` → verifies all **69** Review 1 backend checks (`ALL 69 CHECKS PASSED`).
2. Double-click **`test-review2.bat`** inside `java_project_2` → compiles all Servlets and runs all **23** Review 2 Servlet checks (`ALL 23 REVIEW 2 SERVLET CHECKS PASSED!`).
   - Both test suites use temporary in-memory H2 databases and never touch your saved `data/quiz.mv.db`.

---

## Step 4: Launch the Review 2 Servlet Web Portal (No Tomcat Setup Needed!)

1. Close the Swing Desktop app if it is open (do not run Desktop and Web at the same time on the same H2 database file).
2. Double-click **`run-servlet.bat`**.
3. Wait until you see:
   ```text
   [Servlet Lifecycle] init() completed for AuthServlet -> /login, /register, /setup, /logout
   ...
   Open in browser: http://localhost:8080
   ```
4. **Leave that terminal window open!**
5. Open Chrome or Edge and go to: **`http://localhost:8080`**

---

## Step 5: Try Every Feature in the Browser (Practice Before Your Demo!)

1. **First Login / Setup:**
   - If your database already has users from Review 1, sign in with your existing Admin email & password.
   - If it asks for **Initial Administrator Setup**, create your Admin account (remember your email and 8+ character password!).
2. **Create Accounts (Admin):**
   - Click **Users** in the top bar and add one **Creator** account and one **Participant** account (or register them from `/register`).
3. **Create & Submit a Quiz (Creator):**
   - Click **Logout**, then sign in as the **Creator**.
   - Click **+ Create New Quiz**, fill in Title, Category, Duration (e.g. `60` seconds), and 2 questions (make sure all 4 options are different).
   - Click **Save Quiz Draft**, then click **Submit for Review** next to your quiz.
4. **Approve the Quiz (Admin):**
   - Log out and sign in as **Admin**.
   - Go to **Quizzes** -> click **Inspect** on the pending quiz -> click **Approve Quiz**.
5. **Take the Timed Quiz (Participant):**
   - Log out and sign in as **Participant**.
   - Go to **Quizzes** -> click **Start Quiz**. Notice the live countdown timer!
   - Pick answers and click **Submit Quiz Answers**.
   - You immediately see your graded **Question-by-Question Report** with explanations!
6. **Try the Innovation Features:**
   - Open **Dashboard** (`/dashboard`) to see the **Quizzes by Category** visual bar chart.
   - Go to **Results** -> click **Download CSV Report** to download `quiz-results.csv` (opens directly in Excel!).
   - Go to **Leaderboard** to see the **#1 Gold** ranking and **Per-Quiz Analytics** (average score, highest score, pass rate).
   - Go to **Servlet Monitor** (`/lifecycle`) to see every Servlet's `init()` time, GET/POST counts, active `HttpSession` ID, and live event log.
7. **Stop the Server Cleanly:**
   - Click inside the `run-servlet.bat` terminal window and press **`Ctrl + C`**.
   - Look at the console: you will see `[Servlet Lifecycle] destroy() completed for ...` for all 7 Servlets!

---

## Optional: Deploying to Apache Tomcat 9 (Only If Your Professor Asks)

Your project runs immediately and is verified on the embedded `ServletContainer` (`run-servlet.bat`). If your faculty specifically asks for an Apache Tomcat 9 `.war` file, test these steps on Tomcat 9 beforehand (live Tomcat deployment has not been run in this environment):

1. Double-click **`build-war.bat`** — this creates **`ROOT.war`** containing your compiled Servlets, SQL schema files, database drivers, and `WEB-INF/web.xml`.
2. Copy `ROOT.war` into Tomcat 9's `webapps\` folder (move or delete the default `webapps\ROOT` folder first).
3. Start Tomcat (`bin\startup.bat`) and visit `http://localhost:8080`.

---

## Top 8 Viva Questions & Easy Beginner Answers

1. **Q: What is the Servlet Lifecycle, and where is it in your code?**
   - **A:** Every Java Servlet has 3 lifecycle stages managed by the Servlet container:
     1. **`init(ServletConfig)`** — runs once when the Servlet starts (we initialize the database and record the startup timestamp in `BaseServlet.java`).
     2. **`service(HttpServletRequest, HttpServletResponse)`** — runs on every HTTP request and routes it to **`doGet()`** (for viewing pages/filtering) or **`doPost()`** (for submitting forms).
     3. **`destroy()`** — runs once when the server shuts down to clean up resources.
     - *(Tip: Open `/lifecycle` in the browser to show live proof!)*

2. **Q: How do you handle HTML forms in your Servlets?**
   - **A:** HTML `<form method="post">` forms send data to our Servlets' `doPost()` methods. Inside `AuthServlet`, `DashboardServlet`, `QuizServlet`, and `TakeQuizServlet`, we read single fields using `req.getParameter("fieldName")` and multi-question arrays using `req.getParameterValues("qText")`, validate inputs, and save them to the SQL database via JDBC `PreparedStatement`.

3. **Q: How does Session Management work in your project?**
   - **A:** When a user logs in inside `AuthServlet`, we call `req.getSession(true)` to create a server-side `HttpSession`, set a 30-minute timeout via `session.setMaxInactiveInterval(1800)`, and store the authenticated `User` object and a CSRF security token using `session.setAttribute(...)`. Protected Servlets call `req.getSession(false)` and redirect to `/login` if no user is logged in. When the user logs out, we call `session.invalidate()` so the session can no longer be used.

4. **Q: Why did you create `BaseServlet`?**
   - **A:** To follow clean OOP design (inheritance and avoiding duplicate code). Instead of copy-pasting `init()`, `service()`, `destroy()`, login checks, and CSRF validation into all 7 Servlets, all Servlets extend `BaseServlet`.

5. **Q: How do you prevent security issues like SQL Injection, XSS, or CSRF?**
   - **A:** Every SQL query uses JDBC `PreparedStatement` placeholders (`?`), preventing SQL Injection. Every dynamic value printed to HTML passes through `HtmlTemplate.escapeHtml(...)`, preventing XSS. Every POST form checks a per-session `csrfToken` stored in `HttpSession`, preventing CSRF.

6. **Q: What is `web.xml` used for?**
   - **A:** `webapp/WEB-INF/web.xml` is the standard Java Servlet Deployment Descriptor. It maps each Servlet class (like `quiz.servlet.AuthServlet`) to its URL patterns (like `/login`, `/register`, `/logout`) and sets `<session-timeout>30</session-timeout>`.

7. **Q: What extra features (Innovation) did you add for Review 2?**
   - **A:** We added a **Quizzes by Category** visual chart on the Dashboard (`/dashboard`), a **Ranked Leaderboard & Per-Quiz Analytics** page (`/leaderboard`), **One-Click CSV Results Export** (`/results/export`), a **Live Servlet Lifecycle & Session Monitor** (`/lifecycle`), and **Quiz Search & Category Filtering** (`/quizzes`).

8. **Q: How did you verify your code works without bugs?**
   - **A:** We run two automated test suites against temporary in-memory H2 databases: `ProjectTest` (**69** Review 1 checks) and `Review2ServletTest` (**23** Review 2 Servlet checks covering `init()`, login/logout sessions, quiz CRUD forms, timed quiz submission, leaderboard rankings, CSV download, HTTP 404 handling, and `destroy()`).
