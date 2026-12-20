# RepairOrReplace

A Java 21 Spring Boot application with a responsive HTML, CSS and JavaScript frontend. Spring Security protects sessions and Spring Data JPA maps household records to MySQL. Chart.js, Lucide and Manrope are included locally.

## Build from GitHub

Install Java 21 or later and Maven 3.9+. In the repository folder, run

```sh
mvn clean package
cp target/repair-1.jar RepairOrReplace.jar
java -jar RepairOrReplace.jar --spring.profiles.active=local
```

Visit [localhost:8080](http://localhost:8080). The JAR and personal database are excluded from version control. After building, you can use the macOS launchers below.

## Start on this Mac

Open **Start RepairOrReplace.command** and leave Terminal open. Visit [the local site](http://localhost:8080). Choose **Get Started**, create a personal account and add an appliance. The app supplies no default accounts or sample household records.

This launcher uses the local H2 database under `data/` and only listens on the loopback interface. The local database is separate from MySQL. Keep this folder private. To start manually, open Terminal in this project directory and run

```sh
java -jar RepairOrReplace.jar --spring.profiles.active=local
```

Use Control+C in the running Terminal to stop the server. Java 21 or later is required. Maven is only needed to rebuild the source.

## Use MySQL

Open **Start with MySQL.command**. Enter a MySQL username and password in Terminal. The launcher uses a local MySQL server on port 3306, creates the database named `repair` when permitted and serves [the MySQL version](http://localhost:8081). Use a dedicated database and user with schema and data privileges for that database. Hibernate creates or updates tables on startup. Back up any existing data first. Local preview accounts do not transfer between databases.

For a remote MySQL instance, set DB_URL, DB_USER and DB_PASSWORD in the process environment and run `java -jar RepairOrReplace.jar` without the local profile. Use a verified TLS connection to the database. The default URL is `jdbc:mysql://localhost:3306/repair`. The default user is `repair`.

Alternatively, set DB_PASSWORD, MYSQL_ROOT_PASSWORD and REMEMBER_KEY to separate random secrets in your environment and run `docker compose up --build` from the project folder. Stop any other application using port 8080 first. Compose runs MySQL 8.4 and Java 21 on a private Docker network and publishes the website on 127.0.0.1 port 8080. Its named volume stores the database and file contents. The included Compose network settings are for local development only.

## Try the comparison

1. Add a washing machine purchased five years ago. Set its condition to Good and lifespan to 10 years.
2. Open **Smart Decision** and select **Compare options**. For this example, choose No for hazards and None for confirmed coverage.
3. Enter a three-year period, at least three years of useful life after repair, a 5,000 quote, 6,000 in future repairs and 4,000 annual electricity cost.
4. Enter 18,000 as the new price, 2,000 exchange value and 1,500 annual electricity cost. Leave installation and service charges at zero.
5. Compare costs. Repair is ₹23,000 and replacement is ₹20,500. The difference is ₹2,500. Use **Create savings goal** to plan the purchase.

The comparison assumes both options last the selected period. Existing repair expenses influence reliability and stay out of projected totals. Reported hazards take priority. Costs within 5% of the larger total are treated as comparable. Health scores use age, reported condition, repair frequency, maintenance and user-rated efficiency with weights of 25, 25, 20, 15 and 15 points. These estimates cannot diagnose faults.

## Operating notes

- The app stores uploaded PDF, JPEG and PNG files up to 5 MB as database blobs. Back up the database including those blobs. Exporting personal data downloads JSON with metadata. Download original documents individually from Documents.
- Expense reports use completed records and the selected currency. Electricity estimates are separate. Choose CSV or use Print / PDF and the browser's Save as PDF option.
- Savings contributions track a plan only. The app never moves money. Currency changes preserve older records without converting them.
- In-app reminders refresh with account data and hourly on the server. Password reset requires Spring Mail configuration. Set SPRING_MAIL_HOST, SPRING_MAIL_PORT, SPRING_MAIL_USERNAME, SPRING_MAIL_PASSWORD, MAIL_FROM, APP_URL and the provider's TLS settings. APP_URL is the trusted site origin without a trailing slash. Recovery links expire in 15 minutes.
- To designate an administrator, first register and verify the intended account. As the database operator, run the following SQL with the correct email and sign in again. No public role assignment is available.
  
```sql
UPDATE users SET role = 'ADMIN' WHERE email = 'verified-admin@example.org';
```

- Administrators manage defaults, recycling guidance, verified centre listings, issues and account availability. The directory starts empty. Add verified local entries before recommending collection points.
- For a public deployment configure HTTPS, SECURE_COOKIE=true, a stable random REMEMBER_KEY, a persistent MySQL database, backups, rate limiting, file scanning and a reviewed migration strategy. No public deployment or outbound mail service is included.

## Build and test

Run the following with JDK 21+ and Maven 3.9+ in this folder.

```sh
mvn clean package
cp target/repair-1.jar RepairOrReplace.jar
```

The project targets Java 21 bytecode. The packaged version was built with JDK 23 using release 21. Six calculation tests and a Spring MockMvc lifecycle test run against isolated H2 storage. The lifecycle test checks registration, duplicate accounts, login failures, cross-account isolation, file access, role restrictions, costs, reminders, recurring maintenance, savings, deletion and logout. The local preview also passed a JavaScript form workflow using a simulated DOM against the packaged server. The MySQL, Docker and SMTP configurations have not been verified against live services.

## Code guide

- `src/main/resources/static/` contains the frontend, illustration, local dependencies and third-party licenses.
- `src/main/java/home/App.java` configures security and scheduling. Auth.java manages identity and preferences.
- `Models.java` defines the relational entities. Common fields and foreign keys are typed columns. Additional form fields and calculated snapshots use JSON text through a JPA converter.
- `Api.java` and `Controllers.java` expose the REST endpoints. Records.java validates linked records and generates reminders. Rules.java and Analytics.java calculate decisions, scores, savings and reports.
- `src/test/java/home/` contains the automated tests.
