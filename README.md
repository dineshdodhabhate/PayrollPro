# PayrollPro v2 — Responsive Payroll Management System

**Stack:** HTML5 · CSS3 · JavaScript · Core Java 17 · Java Servlets (Jakarta) · JDBC · MySQL 8 · Apache Tomcat 10.1 · Maven

One web app for **Windows/macOS/Linux desktop browsers, Android Chrome, and iPhone Safari**, with the same server-side business logic and records. The layout adapts to the device; you do not install Java/MySQL on your phone.

## Features actually implemented

- First-run admin account creation and login, session-based access control, PBKDF2-HMAC-SHA256 password hashes, and CSRF tokens for authenticated writes
- Responsive dashboard and mobile slide-out navigation
- Employee add / edit / search / deactivate / reactivate
- Attendance totals (**working/present days**) entered for each monthly payroll; **not** a full daily attendance tracker
- Salary calculations using Java `BigDecimal`
- Payroll history, mark-as-paid, print/save payslip PDF using browser print, CSV export, six-month reports
- Static progressive-web-app manifest and service worker for static assets; payroll requests require server connectivity
- UI illustration and logo in SVG

**Not implemented:** Daily attendance check-in/out, leave approvals, automated EPF/ESI/TDS calculation, employee self-service, multi-role login, password resets, audit log, native Android APK/iOS app, full offline payroll. This is an educational portfolio app and **must not** be used with real employee salary data without security review and statutory compliance work. Brute-force login protection, HTTPS, audit trails, session/cookie hardening, and server production configuration are required for real use.

## Prerequisites

- Oracle JDK 17 (already verified in the user's Command Prompt)
- Eclipse IDE for Enterprise Java and Web Developers
- MySQL Server 8.x and MySQL Workbench (or MySQL CLI)
- Apache Tomcat **10.1.x** (Jakarta Servlet 6)
- Maven 3.9+ (Eclipse includes Maven integration; standalone Maven optional)

## Initial setup (brand new database)

1. In MySQL Workbench, open and run `database/schema.sql` (use MySQL 8).
2. Create a dedicated MySQL account instead of connecting as MySQL root:

   ```sql
   CREATE USER IF NOT EXISTS 'payrollapp'@'localhost' IDENTIFIED BY 'CHOOSE_A_STRONG_LOCAL_PASSWORD';
   GRANT SELECT, INSERT, UPDATE ON payrollpro.* TO 'payrollapp'@'localhost';
   ```

3. Configure environment variables for the Tomcat process. On Windows CMD, for the **current CMD session**:

   ```cmd
   set "PAYROLL_DB_URL=jdbc:mysql://localhost:3306/payrollpro"
   set "PAYROLL_DB_USER=payrollapp"
   set "PAYROLL_DB_PASSWORD=your-actual-password"
   ```

   Start Tomcat from that same CMD session (e.g., `C:\path\to\apache-tomcat-10.1.x\bin\catalina.bat run`) so it inherits them. If starting Tomcat via Eclipse, add these three variables under **Run > Run Configurations > Apache Tomcat > Environment** or to the launch configuration of the specific Tomcat server. Do not commit credentials.

4. In Eclipse: **File > Import > Maven > Existing Maven Projects** and select this `payrollpro` folder.
5. Right-click the project > **Run As > Maven build...**, goals `clean package`. Or from CMD inside `payrollpro`: `mvn clean package`.
6. Deploy `target/payrollpro.war` under Tomcat's `webapps` directory, or configure Eclipse Servers view to deploy the Maven web project to Tomcat 10.1.
7. Visit `http://localhost:8080/payrollpro/`. On first launch, create an admin account (username at least 4 allowed characters, password at least 12 characters).
8. Use Employees to add people, Payroll to generate monthly pay, and Reports to view/export totals.

### Existing v1 users (important)

v2 adds `admins`, `earned_base`, and additional validations. If you've already run the **old** SQL schema, the new `CREATE TABLE IF NOT EXISTS` will **not migrate the existing payroll table**. For development only, if you have no data to preserve, run:

```sql
DROP DATABASE IF EXISTS payrollpro;
```

Then rerun `database/schema.sql`. **This deletes all existing data**. If the data matters, make a backup and perform a proper migration instead; do not run the DROP command.

## Testing on Android / iPhone

1. Start Tomcat on the Windows computer.
2. Ensure phone and PC are connected to the **same trusted Wi-Fi network**.
3. Run `ipconfig` on Windows and find the Wi-Fi adapter's IPv4 address.
4. On the phone open `http://YOUR-PC-IP:8080/payrollpro/` in Chrome (Android) or Safari (iPhone). Replace `YOUR-PC-IP` with the actual address.
5. If the page fails to load, check Windows Firewall and whether Tomcat listens on the LAN interface. Do **not** expose your database port 3306 to the network. Use a trusted local network only; this HTTP test is unencrypted.
6. Verify employee creation, edits, payroll, report exports and payslips on both devices. iOS print-to-PDF behavior differs from Chrome; use the platform print/share sheet.

For a secure public deployment, set up HTTPS, secure cookies, reverse proxy, access controls, and a managed database. Progressive web app installability varies by browser/OS and requires HTTPS or localhost; the project works in browsers without installing as a PWA.

## Payroll formula

```text
Earned base = round(base monthly salary × present days / working days, 2)
Gross       = earned base + allowances
Net         = gross − deductions
```

One payroll record is allowed per employee per `YYYY-MM` month. The calculation assumes the user-supplied working days and manual deductions are appropriate; no statutory deduction formula is included.

## Architecture

```text
Browser (Windows / Android / iOS)
        |  HTML/CSS/JS + HTTP JSON requests
        v
Tomcat 10.1 + Java Servlet (session, CSRF, validation)
        |  Core Java BigDecimal payroll calculations + JDBC
        v
MySQL 8 tables: admins, employees, payroll
```

## Core API routes

| HTTP | Route | Description |
| --- | --- | --- |
| GET | `api/setup-status` | First-run status |
| POST | `api/setup` | Create initial admin (once) |
| POST | `api/login` | Log in |
| GET | `api/session` | Session + CSRF token |
| POST | `api/logout` | Log out |
| GET | `api/dashboard` | Current month's summary |
| GET / POST | `api/employees` | List / add employees |
| PUT | `api/employees/{id}` | Edit employee |
| PATCH | `api/employees/{id}/status` | Set active state |
| GET / POST | `api/payroll` | List / create payroll |
| PATCH | `api/payroll` | Mark payroll paid |

All business API routes require an authenticated session. Mutating business routes require the session CSRF token in `X-CSRF-Token`.

## Resume-ready summary (only after you run/test it)

> Built a responsive Payroll Management System using Java 17, Servlets, JDBC, MySQL, HTML, CSS and JavaScript. Implemented authenticated admin workflows, employee CRUD-style management, attendance-based salary processing using BigDecimal, payslip printing and payroll report exports, with layouts designed for desktop and mobile browsers.


## Project materials

- [Project documentation (PDF)](docs/PayrollPro-Project-Documentation.pdf)
- [Interview presentation (PowerPoint with speaker notes)](docs/PayrollPro-Interview-Presentation.pptx)
- [Application screenshots](docs/screenshots) with fictional data

