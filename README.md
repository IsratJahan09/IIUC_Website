# IIUC University Management System (UMS)

University Management System for International Islamic University Chittagong.
Java 21 · Spring Boot 3.5 · Spring MVC · Spring Security · Spring Data JPA · Thymeleaf · Bootstrap 5 · MySQL 8 · Flyway · Maven.

> **Status: development build, not production-ready.** See [Known limitations](#known-limitations)
> and `docs/TESTING.md`. Do not put real student data into it until the open items there are closed.

## What is in this version (phases 1-12)

| Phase | Module | Highlights |
|---|---|---|
| 1 | Foundation | Public website, contact page, `/status` health page, error pages |
| 2 | Accounts | Registration with admin approval, student ID generation, 4 role dashboards, remember-me, audit log |
| 3 | Security & recovery | Email verification, forgot password with 6-digit OTP (hashed, 5 min, single use, 5 tries, 60 s resend cooldown), rate limits, login lockout (5 wrong passwords = 15 min), change password, account page |
| 4 | Academic structure | Departments, programs with curriculum, semesters (one "current"), courses with prerequisites (cycle check) |
| 5 | Offerings & registration | Sections per semester with an assigned teacher, class times with room/teacher clash checks, student course registration (window, seats, prerequisites, credit limit, time clash), add/drop, class routine |
| 6 | Attendance | Teacher takes attendance per class (present/late/absent), edit window, student view, low-attendance alerts, Excel export |
| 7 | Coursework | Teacher posts announcements and materials (files), assignments with deadline/late/resubmission rules, student submission, grading with feedback |
| 8 | Results | Marks entry (attendance 10, class tests 20, mid 30, final 40), UGC grading, submit → admin publish → student sees grade, GPA/CGPA, printable transcript |
| 9 | Finance | Fee structure per program, waivers, invoice generation, student reports bKash/Nagad/Rocket/bank payments, **staff verification only**, receipts, reminders |
| 10 | Communication | Notifications (bell), notice board by audience, academic calendar, directory, help-desk tickets, contact form |
| 11 | Reports | 8 office reports (enrollment, departments, results, attendance, teachers, finance, dues, assignments), Excel download, print/PDF |
| 12 | Hardening | Settings page, audit log page, upload checks, demo data, tests, documentation |

### How students and teachers are connected (semester-wise)

```
Admin: Semester (current) ──► Course offering = course + section + TEACHER + class times
Student: registers for the section during the registration window  ──► Enrollment
Teacher posts announcement / material / assignment in that section ──► every ENROLLED student
          (portal notification + course page "Stream")                   of that semester only
Teacher: attendance, marks ──► submit ──► Admin publishes ──► student result + CGPA + email
```
Nothing a teacher posts is visible to students of other sections or semesters, and a teacher can
open only the sections assigned to them (everyone else gets "not found").

## Quick start (local)

```bash
cp .env.example .env                 # set DB_PASSWORD, MYSQL_ROOT_PASSWORD, UMS_OTP_SECRET, UMS_SETUP_TOKEN
docker compose up -d                 # MySQL 8.4 + Mailpit (test inbox at http://localhost:8025)
set -a; source .env; set +a          # Windows: see "Maven commands" below
mvn spring-boot:run
```
Open http://localhost:8080/setup to create the first administrator (see below), or load the demo university.

### Free Render preview

The `codex/render-free-preview` branch also includes a free Render preview configuration. It runs a small
MariaDB instance inside the web-service container so the preview does not depend on an external database
route. Render's free filesystem is temporary: data and uploaded files can disappear when the service is
replaced or redeployed. The preview has public pages but no pre-created administrator or demo accounts;
it must not be used for real student records. A first administrator can be created through `/setup` only
after configuring a private `UMS_SETUP_TOKEN` in Render.

### Demo data (optional, development only)

On an **empty** database, start with:
```bash
SPRING_PROFILES_ACTIVE=demo UMS_DEMO_PASSWORD='ChooseAStrong1' mvn spring-boot:run
```
This creates 3 departments, 2 programs, a current semester with registration open, 5 courses,
2 teachers, 1 accounts officer, 1 admin and 3 students already registered in 4 sections, a teacher
announcement, an assignment, fees, invoices, notices and calendar entries.
Accounts: `admin@demo.iiuc.test`, `accounts@demo.iiuc.test`, `rahman@demo.iiuc.test`,
`farhana@demo.iiuc.test`, `mamun@demo.iiuc.test`, `sadia@demo.iiuc.test`, `tanvir@demo.iiuc.test`,
all with the password you put in `UMS_DEMO_PASSWORD` (nothing is hard-coded). It does nothing if data already exists.

### First administrator (real installation)

1. `openssl rand -hex 24` → put it in `.env` as `UMS_SETUP_TOKEN=...`
2. Start the app, open http://localhost:8080/setup, enter the token, your name, email and a strong password.
3. Sign in at `/login`. `/setup` is closed for good. Remove `UMS_SETUP_TOKEN` from `.env`.

## Email: Gmail App Password (step by step)

The app sends verification links, OTP codes and notifications through SMTP. The password is **never**
in the code; it is read from `MAIL_PASSWORD`.

1. Use (or create) a Gmail account for the system, e.g. `iiuc.ums.noreply@gmail.com`.
2. Open https://myaccount.google.com/security → **2-Step Verification** → turn it **on** (required for app passwords).
3. Open https://myaccount.google.com/apppasswords (or search "App passwords" in your Google Account).
4. App name: `IIUC UMS` → **Create**. Google shows a 16-letter password like `abcd efgh ijkl mnop`.
5. Copy it **without spaces** into `.env`:
   ```
   MAIL_HOST=smtp.gmail.com
   MAIL_PORT=587
   MAIL_USERNAME=iiuc.ums.noreply@gmail.com
   MAIL_PASSWORD=abcdefghijklmnop
   MAIL_SMTP_AUTH=true
   MAIL_STARTTLS=true
   MAIL_FROM=IIUC UMS <iiuc.ums.noreply@gmail.com>
   UMS_BASE_URL=http://localhost:8080
   ```
6. Restart the app and use "Forgot password?" on the login page to test.
7. If Google says *"The setting you are looking for is not available"*, 2-Step Verification is off, or the
   account is managed by an organisation that disabled app passwords. Revoke the app password at the same page if it leaks.

Gmail's free limit is about 500 emails per day; for a whole university use the university's own SMTP
server or a transactional email service. For local testing use **Mailpit** instead (no real emails):
`MAIL_HOST=localhost`, `MAIL_PORT=1025`, `MAIL_SMTP_AUTH=false`, `MAIL_STARTTLS=false`, inbox http://localhost:8025.
If `MAIL_HOST` is empty, emails are skipped (and never written to the log).

## Configuration (environment variables)

| Variable | Needed | Meaning |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | yes | MySQL connection |
| `UMS_OTP_SECRET` | yes (prod) | 32+ random chars; HMAC key for OTP codes and email tokens (`openssl rand -hex 32`) |
| `UMS_REMEMBER_ME_KEY` | recommended | 32+ random chars for remember-me cookies |
| `UMS_SETUP_TOKEN` | first run only | one-time token for `/setup` |
| `MAIL_*`, `UMS_BASE_URL` | for email | see the Gmail section |
| `UMS_UPLOAD_DIR` | yes (prod) | folder for uploaded files, outside the project; back it up |
| `UMS_MAX_UPLOAD_MB` | no | default 10 |
| `UMS_STUDENT_AUTO_APPROVE` | no | `true` = students active at once (still need email verification) |
| `SPRING_PROFILES_ACTIVE` | no | `prod` for production, `demo` for demo data |
| `SESSION_COOKIE_SECURE` | prod | `true` behind HTTPS (set automatically by the `prod` profile) |

Academic rules (maximum credits, attendance warning %, attendance edit days, invoice due days) are
changed by the administrator at **Settings** without restarting.

## Requirements

| Tool | Version | Check |
|---|---|---|
| JDK | 21 | `java -version` |
| Maven | 3.9+ (or use IntelliJ's bundled Maven) | `mvn -v` |
| MySQL | 8.x (local install or Docker) | `mysql --version` |

## 1. MySQL configuration

The app reads its database settings from environment variables; defaults are in
`src/main/resources/application.yml`:

| Variable | Default | Meaning |
|---|---|---|
| `DB_URL` | `jdbc:mysql://localhost:3306/iiuc_ums?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8` | JDBC URL |
| `DB_USERNAME` | `ums_user` | MySQL user |
| `DB_PASSWORD` | *(empty)* | MySQL password - **always set this** |

**Option A - Docker (easiest)**
```bash
cp .env.example .env          # edit DB_PASSWORD and MYSQL_ROOT_PASSWORD
docker compose up -d          # starts MySQL 8.4 on port 3306 with database iiuc_ums
```

**Option B - MySQL installed on your machine** (run once as root, e.g. in MySQL Workbench):
```sql
CREATE DATABASE iiuc_ums CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'ums_user'@'localhost' IDENTIFIED BY 'your-strong-password';
GRANT ALL PRIVILEGES ON iiuc_ums.* TO 'ums_user'@'localhost';
FLUSH PRIVILEGES;
```
Then put the same password in `.env` as `DB_PASSWORD`.

MySQL must be running when the app starts: Flyway creates and upgrades all tables automatically
(migrations `V1` to `V9` in `src/main/resources/db/migration`). Never edit a migration that has
already run; add a new `V10__...sql` instead.

## 2. Maven commands

```bash
mvn clean verify                  # compile + run all tests (no MySQL needed)
mvn spring-boot:run               # run the app (needs env vars loaded, see below)
mvn clean package                 # build target/iiuc-ums-0.1.0-SNAPSHOT.jar
java -jar target/iiuc-ums-0.1.0-SNAPSHOT.jar
```

Load `.env` into the terminal first:
- Linux / macOS / Git Bash: `set -a; source .env; set +a`
- Windows PowerShell:
  `Get-Content .env | Where-Object { $_ -match '^[A-Z_]+=' } | ForEach-Object { $n,$v = $_ -split '=',2; Set-Item "env:$n" $v }`

## 3. Run in an IDE

**IntelliJ IDEA (Community or Ultimate)**
1. *File → Open* → select the folder containing `pom.xml` → *Open as Project*. Wait for Maven import.
2. *File → Project Structure → Project → SDK* = **21**.
3. Open `src/main/java/com/iiuc/ums/UmsApplication.java` → click the green ▶ next to `main` → *Run*.
4. Add the database settings: *Run → Edit Configurations → UmsApplication → Environment variables* →
   `DB_USERNAME=ums_user;DB_PASSWORD=your-password;THYMELEAF_CACHE=false`
   (or install the *EnvFile* plugin and point it to `.env`).
5. Tests: right-click `src/test/java` → *Run 'All Tests'*.

**VS Code**
1. Install the *Extension Pack for Java* and *Spring Boot Extension Pack*.
2. *File → Open Folder* → the project folder. Wait for "Java: Ready".
3. Create `.env` from `.env.example`.
4. *Run and Debug* (Ctrl+Shift+D) → choose **IIUC UMS (reads .env)** → ▶. The included
   `.vscode/launch.json` loads `.env` automatically.
5. Tests: *Testing* panel (flask icon) → ▶ Run All.

## 4. URLs to test

| URL | Who | What |
|---|---|---|
| `/` , `/contact` | everyone | Homepage with published PUBLIC notices; contact form |
| `/login`, `/register`, `/forgot-password`, `/verify-email/resend` | everyone | Sign in, registration, OTP reset, new verification link |
| `/admin/dashboard` | ADMIN | Statistics and semester checklist |
| `/admin/academics/departments`, `/programs`, `/semesters`, `/courses` | ADMIN | Academic structure |
| `/admin/offerings`, `/admin/timetable` | ADMIN | Sections, teacher assignment, class times, master routine |
| `/admin/results` | ADMIN | Publish / re-open submitted result sheets |
| `/admin/notices`, `/admin/calendar`, `/admin/settings`, `/admin/audit`, `/admin/users` | ADMIN | Content, rules, audit, accounts |
| `/office/payments`, `/office/invoices`, `/office/fees`, `/office/reports`, `/office/students`, `/office/messages` | ADMIN, STAFF | Accounts office |
| `/instructor/dashboard`, `/instructor/courses` | INSTRUCTOR | Sections → stream, assignments, attendance, marks |
| `/student/dashboard`, `/student/registration`, `/student/courses`, `/student/results`, `/student/fees` | STUDENT | Student portal |
| `/notifications`, `/notices`, `/calendar`, `/directory`, `/support`, `/account` | signed in | Shared pages |
| `/status`, `/api/status` | everyone | Health |

Manual test script for a full semester: `docs/USER_GUIDE.md` → "Try the whole flow".

## Security summary

- BCrypt (cost 12) passwords; CSRF on every form; strict Content-Security-Policy (no inline scripts or styles); session fixation protection.
- Role-based URL rules (`/admin/**`, `/office/**`, `/instructor/**`, `/student/**`) **plus** ownership checks in services
  (a teacher only their sections, a student only their enrollments, invoices and files).
- OTP and email tokens: generated with `SecureRandom`, stored only as HMAC-SHA256 hashes, never logged, never shown in a page,
  expire, single use, limited attempts, rate-limited per account and per IP; responses never reveal whether an email exists.
- Login lockout after 5 wrong passwords (15 minutes); all sessions and remember-me tokens are cleared after a password reset,
  role change or deactivation.
- Uploads: allowed extensions only, size limits, file signature (magic bytes) check, random file names outside the web root,
  downloads only through access-checked URLs with `Content-Disposition: attachment` and `nosniff`.
- Payments are **never** marked paid from the student's form: staff verify the transaction ID against the statement;
  duplicate transaction IDs are refused; verification locks the invoice row. `PaymentGateway` is an interface ready for a real gateway.
- Excel exports neutralise formula injection; audit log records security and admin actions.

## Known limitations

- **Not compiled or run in the build environment used to write this version** (Maven Central was blocked there).
  Java sources were compiled against API stubs and the templates were checked by scripts (see `docs/TESTING.md`).
  Run `mvn clean verify` on your machine first and fix anything it reports.
- No online payment gateway yet (manual verification only), no SMS, no PDF library (use the browser's "Save as PDF").
- Rate limits are in memory (reset on restart; one server only). Use Redis or similar before running several servers.
- No antivirus scan of uploaded files; no automated backups (see `docs/DEPLOYMENT.md`).
- Bangla interface text is not included yet (English only).

## Project structure

```
src/main/java/com/iiuc/ums
├── shared/         config, security (login, OTP hashing, rate limits), mail, storage, audit, web helpers, demo data
├── identity/       users, registration, email verification, password reset, account page, admin user management
├── academics/      departments, programs, curriculum, semesters, courses, prerequisites
├── people/         student profiles
├── enrollment/     offerings (sections), class schedules, registration, access checks
├── attendance/     sessions and records
├── coursework/     announcements, materials, assignments, submissions
├── results/        grade scale, marks, GPA/CGPA, transcript
├── finance/        fees, waivers, invoices, payments, receipts, gateway interface
├── communication/  notifications, notices, calendar, help desk, contact messages, directory
├── reports/        report builder + Excel export
├── settings/       system settings
├── admin/ staff/ student/ instructor/ dashboard/   web controllers per portal
└── home/ contact/ status/                         public pages
src/main/resources
├── db/migration/   V1-V9 Flyway migrations
├── templates/      fragments (page layout, sidebar, widgets), one folder per portal, email/
└── static/         css/app.css, js/app.js, images/
docs/               USER_GUIDE.md, DEPLOYMENT.md, TESTING.md
```
