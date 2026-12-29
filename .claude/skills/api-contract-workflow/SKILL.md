---
name: api-contract-workflow
description: Contract-first workflow for the Pursuit Of Wind API — editing api/openapi.yaml, the DTOs in shared/contract, the fake server and contract tests, in that order. Use whenever an endpoint, field, status code or error code is added, removed or changed, or when the client and fake server disagree.
---

# API contract workflow

`api/openapi.yaml` (OpenAPI 3.1) is the single source of truth. The client, the fake server the tests use and the Ktor server (a separate repository) all conform to it.

## Order of changes (never skip a step)

1. **Spec.** Edit `api/openapi.yaml`. Add or update an `example` for every new schema and response.
2. **DTOs.** Mirror the change in `:shared:contract` (`io.github.esseckers.pursuitofwind.contract`). DTO names end with `Dto`; enums are serialized in `SCREAMING_SNAKE_CASE` exactly as in the spec.
3. **Fake server.** Update the handler in `FakePursuitOfWindServer` (see skill `fake-server`).
4. **Contract tests.** Reach every new status in the tour (`Tour.kt` in `:shared:data` `commonTest`). `FakeServerContractTest` (`jvmTest`) replays every exchange against the spec and fails on an unreached documented status, a schema violation, a missing required header, or a request the spec rejects that the fake accepted. Behavior beyond the schema (whose spot it is, idempotency) gets its own `commonTest`.
5. **Mappers and repositories.** Update DTO↔domain mappers in `:shared:data`. Domain types never leak DTOs to the UI.
6. **Changelog.** Add a line to `api/CHANGELOG.md` (date, change, breaking or not). Raise the minor number of `info.version` in `api/openapi.yaml` for an addition (a new operation, an optional field); a change of wording leaves it.

## Conventions

- Base path `/v1`. Breaking changes require `/v2`; within `/v1` only add optional fields and new operations. Enum values are closed: a new value is a breaking change. Version 2.0.0 broke `/v1` in place, once, before the first store release (ADR 0022); that is no precedent.
- A rider sees only their own data. Another rider's spot is `404 NOT_FOUND`, never `403`: the answer does not say that it exists.
- Routes live in `ApiRoute` (`:shared:contract`); the client, the fake server and the server use it instead of string paths.
- JSON, `camelCase` fields, ISO-8601 UTC timestamps (`2026-07-18T11:00:00Z`), wind speeds in m/s as numbers, bearings in degrees.
- Auth: `Authorization: Bearer <accessToken>`. `401` (with `WWW-Authenticate: Bearer`) means refresh and retry once. Refresh tokens rotate; a `401` on refresh means "sign in anonymously again with the same installation id", which returns the same user. Store the installation id like a credential.
- Authenticated mutations (`POST`, `PUT`, `DELETE`) accept `Idempotency-Key` (UUID); the two token endpoints are safe to repeat without one. The same key with the same body returns the stored response with `Idempotent-Replayed: true`; with a different body `422 IDEMPOTENCY_KEY_REUSED`. Keys are scoped to user + method + path, kept 24 h, and requests with the same key run one at a time.
- Errors: `application/problem+json`:

```json
{
  "type": "/problems/not-found",
  "title": "Not found",
  "status": 404,
  "code": "NOT_FOUND",
  "detail": "There is no spot spt_0042."
}
```

Known codes (`ProblemCode`): `UNAUTHORIZED`, `NOT_FOUND`, `VALIDATION_FAILED`, `IDEMPOTENCY_KEY_REUSED`, `RATE_LIMITED`, `SERVICE_UNAVAILABLE`, `INTERNAL`.

- A list a rider can only fill by hand (their spots) comes whole. A list that can grow without bound uses cursor pagination: `?cursor=&limit=` and `nextCursor` in the response; there is none today.

## Mapping errors on the client

All Ktor exceptions and problem bodies map to `AppError` in one function (`toAppError()`), with a unit test per code. A failure of the device's own storage is `AppError.Storage`: DataStore and the token store wrap theirs in `StorageException` (`storage { }`, `storageErrors()`), since DataStore throws the same `IOException` as the network, and Room's `SQLiteException` maps to it directly. Code above the data layer that reads the cache itself uses `outcomeOf { }` for the same mapping.

## How the contract is checked

`OpenApiContractTest` in `:shared:contract` `jvmTest` (`./gradlew :shared:contract:jvmTest`, part of `./scripts/check.sh`):

- the spec parses with swagger-parser without errors or warnings;
- every path is under `/v1/`; every operation has an `operationId`, a tag, a summary, a 2xx and a `default` response; authenticated operations document `401`; authenticated mutations take `Idempotency-Key`; path parameters are declared;
- `ApiRoute` lists exactly the spec's operations (method, path, operationId, whether a token is needed);
- every schema `examples` entry validates against its schema (networknt, OpenAPI 3.1 dialect, format assertions on) and survives a round trip through its DTO with `ContractJson`; every response example validates and decodes into its DTO;
- every schema maps to a DTO with exactly the same fields, required fields and field types (enums: same values);
- every 4xx and `default` response is `application/problem+json` with the `Problem` schema; error examples use a known `ProblemCode` and the status of their response; every `ProblemCode` is listed in the `Problem` schema;
- `ApiLimits` (field limits for the client's forms and the fake's validation) equals the spec's `maxLength`, `minimum`, `maximum` and `maxItems` (`ApiLimitsContractTest`); a changed limit changes both. Text lengths count code points (`ApiLimits.lengthOf`, `ApiLimits.cut`), as JSON Schema does.

A new schema needs an entry in the test's `dtoBySchema` map and at least one example. A new operation needs an `ApiRoute` entry; update the fake server in the same change.

DTOs use `ContractJson` (`ignoreUnknownKeys`, `explicitNulls = false`, `encodeDefaults = true`). Optional fields are nullable with `= null`; required fields have no default. Timestamps are `kotlin.time.Instant`.

## Definition of done for a contract change

- [ ] `./gradlew :shared:contract:jvmTest` is green (spec, examples, DTO parity).
- [ ] DTO round-trip test (serialize → deserialize) for new types in `commonTest` if the type has special serialization.
- [ ] Contract test passes for the fake.
- [ ] `api/CHANGELOG.md` updated, and `info.version` raised by a minor number if the change is an addition.
