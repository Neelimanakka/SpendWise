# SpendWise

SpendWise is a Java 21 and Spring Boot personal finance application. The browser interface uses HTML, CSS and JavaScript. Spring Data JPA and Hibernate persist data in MySQL.

## Features

- Registration, sign in, remember me, sign out and profile editing
- BCrypt password hashing, server-side sessions and CSRF protection
- Password change and single-use, 20-minute password reset links delivered by SMTP
- User-specific transactions, budgets, dashboard totals and reports
- Income and expense editing, date and category filters, budget warnings and charts
- Responsive interface with a profile menu and password visibility controls

## Install

Install a [Java 21 JDK](https://adoptium.net/temurin/releases/?version=21), [VS Code](https://code.visualstudio.com/), [MySQL Server](https://dev.mysql.com/downloads/mysql/) and [MySQL Workbench](https://dev.mysql.com/downloads/workbench/). Install the VS Code Extension Pack for Java. Maven is included through the wrapper.

Open the folder containing pom.xml in VS Code. In Terminal → New Terminal, check

    java -version
    javac -version

Both should show Java 21. If necessary, set JAVA_HOME to your installed JDK folder and prepend its bin directory to PATH.

    $env:JAVA_HOME = "C:\path\to\jdk-21"
    $env:Path = "$env:JAVA_HOME\bin;$env:Path"

## Database setup

1. Start MySQL Server and connect in Workbench.
2. Open and execute database/create-database.sql to create spendwise_db.
3. Use a MySQL account with access to this database. Hibernate creates tables and adds columns on startup. Schema updates require suitable DDL privileges.
4. For an existing SpendWise database, take a backup before starting the updated application. After the first startup, run database/upgrade-ownership.sql in Workbench to remove the old global budget uniqueness index. The new index includes the user ID.
5. Existing records remain unassigned and are hidden from all accounts. Register the intended owner, then edit the empty @owner_email value in database/claim-legacy-records.sql and run it only if that person owns all unassigned records. Check for category/month budget conflicts first. For multiple owners, have a database administrator assign each record explicitly. Keep the backup until verified.

The application never assigns old records automatically. The SQL scripts are intended for MySQL Workbench. For production, use reviewed, versioned migrations and disable Hibernate schema updates after migration.

## Run in PowerShell

Enter your database credentials in the current terminal. The password prompt hides input. The environment variable is available to the application process and should be cleared after stopping it.

    $env:SPENDWISE_DB_USER = Read-Host "MySQL username"
    $pw = Read-Host "MySQL password" -AsSecureString
    $env:SPENDWISE_DB_PASSWORD = [System.Net.NetworkCredential]::new("", $pw).Password
    $env:SPRING_PROFILES_ACTIVE = "local"
    .\mvnw.cmd spring-boot:run

Open http://localhost:8080. Stop with Ctrl+C. The local profile creates the demo account admin@spendwise.com with password SpendWise@123 if it does not already exist. It never overwrites an existing account. Do not enable the local profile on a shared or production server. Without that profile no demo account is created.

    Remove-Item Env:SPENDWISE_DB_PASSWORD
    Remove-Item Env:SPENDWISE_DB_USER
    Remove-Item Env:SPRING_PROFILES_ACTIVE
    $pw.Dispose()

The default JDBC address is jdbc:mysql://localhost:3306/spendwise_db?serverTimezone=UTC. Set SPENDWISE_DB_URL to override it. Set SPENDWISE_CURRENCY to an ISO code such as INR for display formatting. No currency conversion is performed.

## Password reset email

Configure a trusted SMTP server before using Forgot Password. Without it, the app reports that delivery is unavailable. Use a separate SMTP credential and enter its password with the same secure prompt as above.

    $env:SPENDWISE_MAIL_ENABLED = "true"
    $env:SPENDWISE_MAIL_HOST = "smtp.example.com"
    $env:SPENDWISE_MAIL_PORT = "587"
    $env:SPENDWISE_MAIL_USER = Read-Host "SMTP username"
    $mailPw = Read-Host "SMTP password" -AsSecureString
    $env:SPENDWISE_MAIL_PASSWORD = [System.Net.NetworkCredential]::new("", $mailPw).Password
    $env:SPENDWISE_MAIL_FROM = Read-Host "Sender email"
    $env:SPENDWISE_PUBLIC_URL = "http://localhost:8080"

Set these before starting the app. Use HTTPS and SPENDWISE_SECURE_COOKIE=true when deploying behind a trusted HTTPS endpoint. Configure the public URL to the exact trusted application origin. Keep credentials out of source control and clear the mail password environment variable after use.

## Test

    .\mvnw.cmd -B -ntp test
    .\mvnw.cmd -B -ntp package

Automated tests use H2 in memory and a mocked mail sender. They cover registration, invalid login, logout, password changes and reset reuse, CSRF, profile updates, ownership isolation, transactions, budgets and reports. A live MySQL and SMTP server must be verified in your environment.

For a manual check, sign in with the local demo, add income and an expense, set a budget, then inspect Reports. Register another account and confirm its ledger is empty. Sign out and try opening /dashboard.html. Test password reset after configuring SMTP.

## Architecture

    src/main/java/com/spendwise/
        controller/   REST endpoints
        service/      Account and finance rules
        repository/   JPA database access
        model/        Users, reset tokens, transactions and budgets
        dto/          Validated request and response records
        security/     Spring Security and current account lookup
        config/       Local demo account initialization
        exception/    API error responses
    src/main/resources/
        application.properties
        static/       Login, dashboard, styles and scripts
    src/test/         Integration tests and H2 settings
    database/         Database creation and ownership migration scripts

The server determines ownership from the authenticated session. Finance queries include the account ID. A balance is income minus expenses. Monthly savings uses the selected month. Budget warnings begin at 80%.

## Troubleshooting

- **Access denied for MySQL user** — re-enter the credentials in the same terminal used to start Maven and check grants.
- **Connection refused** — start MySQL Server and check its port.
- **Unknown database** — run the database creation script.
- **Java release 21 error** — check JAVA_HOME and java -version.
- **403 on a form** — refresh the page and sign in again if the session expired.
- **Reset email unavailable** — check SMTP host, sender and credentials.
- **Port already in use** — set $env:PORT = "8081" and update the public URL.
