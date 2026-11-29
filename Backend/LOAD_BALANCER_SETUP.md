# Profile service load balancing

## Start the full stack locally on Windows

Use a running local MySQL server, a JDK (Java 21 is the project target), Maven, and Node.js. From the repository root, copy `Backend/.env.example` to `Backend/.env` if that file is missing. Set `DB_PASSWORD` for your local MySQL account, a shared `JWT_SECRET` of at least 32 bytes, and `PHARMACY_INTERNAL_TOKEN` for Pharmacy and Order. Set `DB_USERNAME` if your MySQL account differs from the example. The account needs access to the seven application schemas, or permission to create them when they are absent. The launcher can also pick up `PHARMACY_INTERNAL_TOKEN` from the root `.env` in existing checkouts.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\start-local.ps1
```

Open `http://localhost:5173` for the frontend or `http://localhost:8761` for Eureka. The launcher uses Auth on 8071, Gateway on 8080, both Profile instances on 8081 and 8082, and the remaining API services on 8083 through 8087. Startup checks the applications' health and requests the doctor directory through the Gateway and the Vite proxy. Build and service logs are under `.local-services`, and builds there use copies of the source so the checked-in build outputs are left alone. Background processes started by the launcher can be stopped with `Stop-Process -Id` using the PIDs it prints when they are ready.

## Architecture

Each service has its own Maven project. They use Java 21, Spring Boot 3.5.6, and Spring Cloud 2025.0.3.

| Component | Port | Discovery / route |
|---|---:|---|
| MySQL | 3306 | Existing `medicurex_profiles` schema |
| Eureka Discovery | 8761 | Dashboard at `http://localhost:8761` |
| Profile instance 1 | 8081 | Eureka service ID `profile-service` |
| Profile instance 2 | 8082 | Eureka service ID `profile-service` |
| API Gateway | 8080 | `/api/profiles/**` to `lb://profile-service` |

Both Profile instances use the same service name and separate Eureka IDs (`profile-service:8081` and `profile-service:8082`). Eureka supplies the instance list and Spring Cloud LoadBalancer chooses an available instance. The Gateway continues to use its explicit routes for the other services.

Discovery runs as a Eureka server and does not register itself. Auth and the backend microservices are Eureka clients. The existing Profile endpoint `GET /api/profiles/doctor/directory` is permitted without authentication by Profile's security configuration. The Gateway forwards the path unchanged, so it can be used to verify routing without changing authentication behavior.

## MySQL configuration

The Profile database remains MySQL. Its existing database name is `medicurex_profiles`; its JDBC URL and `createDatabaseIfNotExist=true` option are preserved. Hibernate continues to use `ddl-auto=update`; no drop/create schema behavior was introduced. The Profile entity mappings and JPQL repositories remain unchanged. H2 stays test-scoped and is used only by the existing test resources.

The MySQL driver is present with runtime scope. The Profile password is read from `PROFILE_DB_PASSWORD` or, as a fallback, `DB_PASSWORD`; it is no longer stored as a source default. The username defaults to `root` and can be overridden with `PROFILE_DB_USERNAME` or `DB_USERNAME`. Do not print the password or put it in command arguments or documentation.

On Windows, MySQL commonly runs as service `MySQL80`. To check the Profile schema interactively:

```powershell
mysql -h localhost -P 3306 -u root -p -D medicurex_profiles -e "SELECT DATABASE();"
```

The MySQL client prompts for the password without including it in the command. If the database is absent, the existing JDBC URL requests creation; the MySQL user still needs permission to create/use it.

## Run services with Maven

Start MySQL and use a JDK that supports Java 21. The application account needs access to the seven schemas or permission to create them on first startup.

Copy `Backend/.env.example` to `Backend/.env` if needed. Fill in `DB_USERNAME` and `DB_PASSWORD` for local MySQL, a shared `JWT_SECRET` of at least 32 bytes, and a shared `PHARMACY_INTERNAL_TOKEN` for Pharmacy and Order. Set `ADMIN_PASSWORD` if you want Auth to seed an admin account. If you previously kept the pharmacy token in the repository root `.env`, copy that value into `Backend/.env`.

`mvn spring-boot:run` loads this file for every service. Use Java properties syntax with one `KEY=value` per line and omit surrounding quotes. Escape literal backslashes as `\\`. Values already set in the terminal environment take precedence over the file.

Run these commands from `Backend`, each in a separate terminal. Wait for Discovery to start before running the API services. Start Gateway after the APIs are up so its registry already contains them.

| Service | Port | Command from `Backend` |
|---|---:|---|
| Eureka Discovery | 8761 | `mvn -f medicurex-discovery/pom.xml spring-boot:run` |
| Auth | 8071 | `mvn spring-boot:run` |
| Profile | 8081 | `mvn -f medicurex-profile/pom.xml spring-boot:run` |
| Appointment | 8083 | `mvn -f medicurex-appointment/pom.xml spring-boot:run` |
| Chat | 8084 | `mvn -f medicurex-chat/pom.xml spring-boot:run` |
| Prescription | 8085 | `mvn -f medicurex-prescription/pom.xml spring-boot:run` |
| Pharmacy | 8086 | `mvn -f medicurex-pharmacy/pom.xml spring-boot:run` |
| Order | 8087 | `mvn -f medicurex-order/pom.xml spring-boot:run` |
| API Gateway | 8080 | `mvn -f medicurex-gateway/pom.xml spring-boot:run` |

You can also run `mvn spring-boot:run` directly from any service directory. Check `http://localhost:<port>/actuator/health` for `UP` and use the Eureka dashboard at `http://localhost:8761` to see registered services. Stop a Maven run with Ctrl+C.

For the load-balancing check below, enable the instance header on the first Profile process and start a second Profile process on 8082 in another terminal:

```powershell
mvn -f medicurex-profile/pom.xml spring-boot:run "-Dspring-boot.run.arguments=--app.instance-diagnostics.enabled=true"
```

```powershell
mvn -f medicurex-profile/pom.xml spring-boot:run "-Dspring-boot.run.arguments=--server.port=8082 --app.instance-diagnostics.enabled=true"
```

Both processes use the same MySQL schema. The optional `X-Medicurex-Instance` response header reports the application name and port.

## Verify registration and Gateway routing

Confirm all expected listeners before sending traffic:

```powershell
Test-NetConnection localhost -Port 3306
Test-NetConnection localhost -Port 8761
Test-NetConnection localhost -Port 8081
Test-NetConnection localhost -Port 8082
Test-NetConnection localhost -Port 8080
```

Open `http://localhost:8761` and verify that `PROFILE-SERVICE` has two instances with status `UP`. The discovery endpoint can also be checked with:

```powershell
Invoke-RestMethod -Uri 'http://localhost:8761/eureka/apps/PROFILE-SERVICE' -Headers @{ Accept = 'application/json' }
```

After Eureka and the Gateway have refreshed their registry, send repeated requests through the Gateway:

```powershell
$results = 1..20 | ForEach-Object {
    $response = Invoke-WebRequest `
        -Uri 'http://localhost:8080/api/profiles/doctor/directory' `
        -Method Get `
        -UseBasicParsing

    [pscustomobject]@{
        Request  = $_
        Status   = [int]$response.StatusCode
        Instance = $response.Headers['X-Medicurex-Instance']
    }
}

$results | Format-Table -AutoSize
$results | Group-Object Instance | Select-Object Name, Count | Format-Table -AutoSize
$instances = @($results.Instance | Sort-Object -Unique)
if ($instances.Count -lt 2) {
    throw 'Responses did not identify both Profile instances. Check Eureka and Gateway logs.'
}
```

The two instance IDs demonstrate that both processes handled Gateway requests. Selection is made by Spring Cloud LoadBalancer over the available Eureka instances; exact alternation is not guaranteed if instance health, registry refresh, retries, or concurrent traffic affect a request.

## Troubleshooting

- **MySQL connection refused:** ensure Windows service `MySQL80` is running and port 3306 is listening.
- **Access denied for `root`:** check `DB_PASSWORD` in `Backend/.env` and any environment override, and check that the account can use `medicurex_profiles`.
- **Database not found:** confirm the JDBC URL still targets `medicurex_profiles`; the configured URL requests schema creation, subject to the account's MySQL grants.
- **Profile port conflict:** Start each Profile instance on its assigned port. Check for a second process listening on 8081 or 8082 if either fails to bind.
- **No Profile instances in Eureka:** wait for startup and registry refresh; confirm both Profile processes use different `SERVER_PORT` values, keep Eureka enabled, and inspect their logs for MySQL or registration errors.
- **Gateway returns 503:** confirm the registry shows Profile instances as `UP` and Gateway fetches from the configured Discovery URL.
- **Gateway returns 404:** use the existing path `/api/profiles/doctor/directory` through port 8080; the route does not strip the `/api/profiles` prefix.
- **Diagnostic header missing:** pass `--app.instance-diagnostics.enabled=true` to each Profile process. It is off by default.
