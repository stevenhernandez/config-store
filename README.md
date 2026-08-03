# config-store

A Spring Boot 3 service for managing **feature flags** and **typed configuration entries** across a multi-server deployment.

Changes are pushed in real-time to subscribers via **Server-Sent Events (SSE)** and **webhooks**.

---

## Features

| Capability | Detail |
|---|---|
| Feature flags | Named boolean toggles with enabled/disabled state |
| Config entries | Typed key-value store (STRING, INTEGER, BOOLEAN, DOUBLE, JSON) |
| SSE push | `GET /api/events` — persistent stream, one JSON event per change |
| Webhook push | Register HTTP endpoints; events POSTed on every change |
| 3 storage backends | IN_MEMORY (default), FILE (JSON), DATABASE (JPA/H2/Postgres) |
| Client library | `ConfigStoreClient` — zero-Spring, embeddable in any JVM project |

---

## Quick Start

```bash
./gradlew bootRun
```

The server starts on port 8080 with an in-memory backend.

---

## REST API

### Feature flags

```
GET    /api/flags                     list all flags
GET    /api/flags/{name}              get one flag
PUT    /api/flags/{name}              create or replace a flag
PATCH  /api/flags/{name}/enabled      toggle enabled state
DELETE /api/flags/{name}              delete a flag
```

**Create or replace:**
```http
PUT /api/flags/dark-mode
Content-Type: application/json

{"enabled": true, "description": "Enable dark UI"}
```

**Toggle:**
```http
PATCH /api/flags/dark-mode/enabled
Content-Type: application/json

{"enabled": false}
```

---

## Authentication

Every endpoint requires a shared secret in the `X-API-Key` header — the REST API, the
SSE stream and the MCP endpoint alike. There are no public paths.

Set it via `CONFIGSTORE_API_KEY`. **The service will not start without one**, which is
deliberate: a blank key would leave every path answering 401, and that reads as a
credential bug rather than an unset variable.

```bash
export CONFIGSTORE_API_KEY="$(openssl rand -hex 32)"
```

One consequence worth knowing: **browser `EventSource` cannot set custom headers**, so
a browser-based subscriber to `/api/events` needs a proxy that injects the key. Java
clients using `HttpClient` are unaffected.

The H2 console is disabled (`spring.h2.console.enabled: false`). It was a browser UI
and so could not send the header anyway, but "not registered" is a stronger guarantee
than "unreachable" and does not depend on the filter chain staying as it is. Use the
REST API to inspect stored values.

The key is a shared secret: it gives no per-caller attribution, and rotating it means a
restart. That is the trade for needing no identity provider.

---

### Config entries

```
GET    /api/config                    list all entries
GET    /api/config/{key}              get one entry
PUT    /api/config/{key}              create or replace an entry
PATCH  /api/config/{key}/value        update value only (preserves type + description)
DELETE /api/config/{key}              delete an entry
```

**Create:**
```http
PUT /api/config/payments.timeout-ms
Content-Type: application/json
X-API-Key: <your key>

{"value": "5000", "valueType": "INTEGER", "description": "HTTP timeout in ms"}
```

Value types: `STRING` (default), `INTEGER`, `BOOLEAN`, `DOUBLE`, `JSON`

---

### SSE event stream

```
GET /api/events          (text/event-stream)
```

```bash
curl -N -H "X-API-Key: $CONFIGSTORE_API_KEY" http://localhost:8080/api/events
```

Each event is a JSON object:

```json
{
  "type": "UPDATED",
  "kind": "FEATURE_FLAG",
  "key": "dark-mode",
  "payload": { "name": "dark-mode", "enabled": true, ... },
  "occurredAt": "2026-01-15T10:00:00Z"
}
```

Types: `CREATED`, `UPDATED`, `DELETED`  
Kinds: `FEATURE_FLAG`, `CONFIG_ENTRY`

---

### Webhooks

```
GET    /api/webhooks      list registered URLs
POST   /api/webhooks      register a URL
DELETE /api/webhooks      deregister a URL
```

```http
POST /api/webhooks
Content-Type: application/json

{"url": "http://my-service/hooks/config-change"}
```

On every change, the store fires a POST with the same JSON payload as SSE events.

---

## Storage Backends

Set `configstore.storage.type` in `application.yml`:

| Value | Description |
|---|---|
| `IN_MEMORY` | (default) Thread-safe, no persistence — ideal for local dev and tests |
| `FILE` | JSON file, survives restart. Path via `configstore.file.path` |
| `DATABASE` | Spring Data JPA. Configure `spring.datasource.*` for your DB |

### FILE backend

```yaml
configstore:
  storage:
    type: FILE
  file:
    path: /var/data/config-store.json
```

### DATABASE backend

```yaml
configstore:
  storage:
    type: DATABASE
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/configstore
    username: configstore
    password: secret
  jpa:
    hibernate:
      ddl-auto: update
```

---

## Client Library

`ConfigStoreClient` is a standalone Java class (no Spring dependency) you can drop into any JVM service:

```java
ConfigStoreClient client = new ConfigStoreClient(
        "http://config-store:8080", System.getenv("CONFIGSTORE_API_KEY"));

// Feature flag check
boolean enabled = client.isFlagEnabled("dark-mode");   // false if flag doesn't exist

// Config value
String timeout = client.getConfigValue("payments.timeout-ms").orElse("5000");

// Register for push notifications
client.registerWebhook("http://my-service/hooks/config-change");
```

---

## Project Structure

```
src/
  main/java/com/feanor114/configstore/
    ConfigStoreApplication.java
    model/
      FeatureFlag.java        JPA entity + copy methods
      ConfigEntry.java        JPA entity + typed accessors
      ChangeEvent.java        Record broadcast on every change
    storage/
      StorageBackend.java     Interface for all backends
      InMemoryStorageBackend.java
      FileStorageBackend.java
      DatabaseStorageBackend.java
      jpa/
        FeatureFlagRepository.java
        ConfigEntryRepository.java
    service/
      FeatureFlagService.java
      ConfigEntryService.java
      ChangeNotificationService.java   SSE emitter registry + webhook dispatch
    web/
      FeatureFlagController.java
      ConfigEntryController.java
      EventStreamController.java
      WebhookController.java
    client/
      ConfigStoreClient.java
  test/java/com/feanor114/configstore/
    model/                   Unit tests for model copy methods + typed accessors
    storage/                 InMemoryStorageBackend tests
    service/                 FeatureFlagService + ConfigEntryService tests (Mockito)
    web/                     Controller slice tests (@WebMvcTest)
    integration/             Full-stack integration tests (real Spring context + in-memory backend)
```

---

## Dependencies

| Artifact | Version |
|---|---|
| Spring Boot | 3.3.5 |
| Spring Data JPA | (BOM) |
| H2 (runtime) | (BOM) |
| Jackson Databind + JSR310 | (BOM) |
| JUnit Jupiter | (BOM) |
| AssertJ | (BOM) |
| Mockito | (BOM) |

Java 21, Gradle 9.

---

## Building and Testing

```bash
./gradlew test        # run all tests
./gradlew bootRun     # start server
./gradlew bootJar     # build runnable jar → build/libs/config-store-1.0.0-SNAPSHOT.jar
```
