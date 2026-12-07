# CardDemo modern

Java 17 / Spring Boot 3 / PostgreSQL rewrite of CardDemo. The COBOL application under `../app` is unchanged and stays the reference implementation.

## Build and test

```
./mvnw verify
```

Tests start PostgreSQL with Testcontainers, so Docker must be running.

## Run

```
./mvnw spring-boot:run
```

The database is set with `CARDDEMO_DB_URL`, `CARDDEMO_DB_USERNAME` and `CARDDEMO_DB_PASSWORD` (default `jdbc:postgresql://localhost:5432/carddemo`, `carddemo`/`carddemo`). Flyway migrations go in `src/main/resources/db/migration`.
