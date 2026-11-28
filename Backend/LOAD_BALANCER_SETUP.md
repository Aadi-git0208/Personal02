# Profile service load balancing

## Architecture

The existing modules are standalone Maven projects, not a multi-module root build. They use Java 21, Spring Boot 3.5.6, and Spring Cloud 2025.0.3.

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

MySQL is running as service `MySQL80`, and a TCP connection to `localhost:3306` succeeded during inspection. The MySQL login, password, and database access were not verified in this run. To check them interactively without echoing the password, use:

```powershell
mysql -h localhost -P 3306 -u root -p -D medicurex_profiles -e "SELECT DATABASE();"
```

The MySQL client prompts for the password without including it in the command. If the database is absent, the existing JDBC URL requests creation; the MySQL user still needs permission to create/use it.

## Start services in PowerShell

Use separate VS Code terminals from `D:\MediCurex\Personal02\Backend`. Start MySQL first and ensure Java 21 and Maven 3.6.3 or newer are available.

### Terminal 1 — Eureka Discovery

```powershell
cd D:\MediCurex\Personal02\Backend
mvn -f medicurex-discovery\pom.xml spring-boot:run
```

### Terminals 2 and 3 — Profile instances

In **each** Profile terminal, read the password without echoing it and set it in that terminal's environment. Maven and the Spring process inherit the variable; the value is not printed:

```powershell
$env:DB_USERNAME = "root"
$securePassword = Read-Host "MySQL root password" -AsSecureString
$passwordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
try {
    $env:DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPointer)
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer)
    Remove-Variable securePassword, passwordPointer
}
Remove-Item Env:PROFILE_DB_PASSWORD -ErrorAction SilentlyContinue
```

Then run the first instance in Terminal 2:

```powershell
$env:SERVER_PORT = "8081"
mvn -f medicurex-profile\pom.xml spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--app.instance-diagnostics.enabled=true"
```

Run the second instance in Terminal 3 after repeating the secure environment setup:

```powershell
$env:SERVER_PORT = "8082"
mvn -f medicurex-profile\pom.xml spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--app.instance-diagnostics.enabled=true"
```

The optional local diagnostic response header is `X-Medicurex-Instance`; it reports only the application name and port. It is disabled by default. Omit the `--app.instance-diagnostics.enabled=true` argument or set it to `false` to disable it. Both Profile instances use the same persistent MySQL schema.

### Terminal 4 — API Gateway

```powershell
cd D:\MediCurex\Personal02\Backend
mvn -f medicurex-gateway\pom.xml spring-boot:run
```

The Gateway is configured on port 8080 and fetches Eureka's registry at `http://localhost:8761/eureka/`. If starting the Auth application as well, note that its existing default port is also 8081. Keep its configuration unchanged and start it on another port, for example:

```powershell
mvn -f pom.xml spring-boot:run "-Dspring-boot.run.arguments=--server.port=8089"
```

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
- **Access denied for `root`:** re-enter the correct password in the secure PowerShell prompt, confirm `DB_PASSWORD` is set in that terminal without displaying it, and check that the account can use `medicurex_profiles`.
- **Database not found:** confirm the JDBC URL still targets `medicurex_profiles`; the configured URL requests schema creation, subject to the account's MySQL grants.
- **Profile port conflict:** Auth also defaults to port 8081. Run Auth with the documented 8089 override or keep it stopped during the Profile load-balancing check. Do not run two services on the same port.
- **No Profile instances in Eureka:** wait for startup and registry refresh; confirm both Profile processes use different `SERVER_PORT` values, keep Eureka enabled, and inspect their logs for MySQL or registration errors.
- **Gateway returns 503:** confirm the registry shows Profile instances as `UP` and Gateway fetches from the configured Discovery URL.
- **Gateway returns 404:** use the existing path `/api/profiles/doctor/directory` through port 8080; the route does not strip the `/api/profiles` prefix.
- **Diagnostic header missing:** pass `--app.instance-diagnostics.enabled=true` to each Profile process. It is off by default.

## Changes and validation status

Changed files:

- `medicurex-profile/pom.xml` — H2 remains test-scoped; MySQL remains runtime-scoped.
- `medicurex-profile/src/main/resources/application.properties` — Profile port is configurable with default 8081, Eureka registration is enabled, instance IDs include the port, and the datasource password is environment-based.
- `medicurex-profile/src/main/resources/application-local.properties` — local profile explicitly retains MySQL and the existing non-destructive schema update behavior.
- `medicurex-profile/src/test/resources/application.properties` — H2 test database uses `sa` with an empty password; Eureka stays disabled for tests.
- `medicurex-gateway/pom.xml` — includes the Spring Cloud LoadBalancer starter.
- `medicurex-profile/src/main/java/com/medicurex/profile/diagnostics/InstanceDiagnosticFilter.java` and its test — optional instance identification header.
- `LOAD_BALANCER_SETUP.md` — this runbook.

Discovery remains configured on 8761 with self-registration and registry fetching disabled. Existing Gateway routes, Auth configuration, APIs, database schema behavior, JWT, security, and CORS settings were preserved. The root Auth app's 8081 port conflict is handled through a run-time port override rather than a production configuration change.

Java 21.0.8 is available. `mvn -version` failed because PowerShell cannot resolve `mvn`, and no Maven Wrapper exists in the backend. The Profile tests, Discovery build, Gateway tests, Java compilation, service startup, Eureka registration, and load-balancing request loop were not executed. MySQL TCP reachability succeeded, but credentials and database access remain unverified. No test or runtime success is claimed.

Once Maven is available, run these commands from the Backend directory:

```powershell
mvn -f medicurex-profile\pom.xml clean test
mvn -f medicurex-discovery\pom.xml clean test
mvn -f medicurex-gateway\pom.xml clean test
```
