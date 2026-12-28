# Kassandra – Copilot Agent Instructions

Trust these instructions. Only search the codebase if information here is incomplete or appears incorrect.

---

## Development Environment

- **IDE:** IntelliJ IDEA on **Windows 11**
- **Shell:** IntelliJ's integrated terminal uses **Git Bash** — always generate terminal/shell commands as Bash (not
  PowerShell or CMD).

### Accessing Web Pages from the Terminal

Use **`curl`** — it is available in Git Bash and works correctly. `wget` is **not** available.

```bash
# Fetch a URL silently and print to stdout
curl -s https://example.com

# Fetch with a timeout
curl -s --max-time 10 https://example.com

# Save response to a file
curl -s -o output.html https://example.com

# Follow redirects
curl -s -L https://example.com

# Fetch JSON API and pipe through a pager
curl -s https://api.example.com/data | head -40
```

> **Note:** `wget` is not installed in this Git Bash environment. Always use `curl` instead.

---

## What This Repository Is

**Kassandra** is an open-source, self-hosted project management server written in Java. It provides effort estimation,
Gantt-chart generation, burn-down charts, sprint tracking, user/team management, OIDC authentication, and an AI
assistant. It is a single-jar Spring Boot + Vaadin application backed by an embedded H2 database.

---

## Technology Stack

| Layer      | Technology                                                                 |
|------------|----------------------------------------------------------------------------|
| Language   | Java 25 (Amazon Corretto 25.0.1)                                           |
| Build      | Apache Maven 3.8.5 (`pom.xml`)                                             |
| Framework  | Spring Boot 4.2.0                                                          |
| UI         | Vaadin 25.3.5 (Vaadin Flow + React frontend)                               |
| Database   | H2 (file-backed in production, in-memory for tests)                        |
| Security   | Spring Security + OIDC (Keycloak)                                          |
| AI         | Spring AI 2.1.0 (OpenAI-compatible endpoint, e.g. LMStudio)               |
| Charts     | Apache Batik (SVG)                                                         |
| Testing    | JUnit 5, Spring Boot Test, Selenium 4, Testcontainers + Keycloak container |
| Code style | Spotless (Eclipse formatter for Java; Prettier 3.3.3 for TypeScript)       |
| Coverage   | JaCoCo 0.8.14                                                              |

---

## Key Source Paths

```
src/main/java/de/bushnaq/abdalla/kassandra/
  Application.java                        # Spring Boot entry point (@SpringBootApplication)
  config/                                 # KassandraProperties, DefaultEntitiesInitializer, CacheConfig
  dao/                                    # JPA entity classes (ProductDAO, SprintDAO, TaskDAO, …)
  dto/                                    # API DTOs (Product, Sprint, Task, User, …)
  repository/                             # Spring Data JPA repositories
  rest/
    controller/                           # REST controllers (@RequestMapping("/api/…"))
    api/                                  # REST client stubs used by tests (AbstractApi, ProductApi, …)
  security/                               # SecurityConfig, OidcSecurityConfig, SecurityUtils
  service/                                # AclSecurityService, ProductAclService, UserRoleService
  ui/
    view/                                 # Vaadin views (MainLayout, Products, AllSprintsList, …)
    component/                            # Reusable Vaadin components
  report/
    gantt/ burndown/ calendar/            # SVG chart generators
  ai/                                     # Spring AI integration, TTS engines, MCP tools
    mcp/
      AiAssistantService.java             # Central AI chat service; wires all tool beans
      ApiConfiguration.java              # @Configuration – creates *ApiAdapter beans
      AgentThinking.java                 # Record injected by AugmentedToolCallbackProvider for inner reasoning
      QueryResult.java                   # Return type: final text + List<ThinkingStep>
      ThinkingStep.java                  # Records tool name + AgentThinking for one tool call
      SessionToolActivityContext.java    # Buffers + streams activity messages to UI
      ToolActivityContextHolder.java     # ThreadLocal holder for SessionToolActivityContext
      api/
        product/ feature/ version/       # *Tools beans (@Tool methods) + *ApiAdapter (REST calls)
        sprint/ user/ usergroup/
        AuthenticationProvider.java      # Supplies OIDC token for API calls

src/main/resources/
  application.properties                  # Runtime configuration
  META-INF/                               # Spring configuration

src/test/java/de/bushnaq/abdalla/kassandra/
  rest/api/                               # REST API unit tests (ProductApiTest, SprintApiTest, …)
  report/gantt/ burndown/ calendar/       # Chart regression tests
  ui/view/                                # Selenium UI tests (eligible tests run in CI – see below)
  util/                                   # AbstractTestUtil, H2DatabaseStateManager, DTOAsserts
  ui/util/
    AbstractUiTestUtil.java               # Base class for all tests
    AbstractKeycloakUiTestUtil.java       # Base for Keycloak-authenticated UI tests

src/test/resources/
  application.properties                  # Test overrides (in-memory H2, OIDC stubs)
  keycloak/project-hub-realm.json         # Keycloak realm for Testcontainers
  .testcontainers.properties              # testcontainers.reuse.enable=true
```

---

## Build & Validate

### 1. Compile & package (skip tests)

```bash
mvn -B package --file pom.xml -DskipTests
```

- Produces `target/kassandra.jar` (Spring Boot fat JAR).
- Takes ~20 seconds on a warm Maven cache.
- **Always run this first** after cloning or changing dependencies.

### 2. Run fast unit tests only (recommended default)

```bash
mvn test -Dtest="ProductApiTest,CriticalTest"
```

- Pass any comma-separated list of `@Tag("UnitTest")` class names to `-Dtest=` to run only the fast, self-contained
  tests.
- No Docker, no Keycloak, no external services required. Completes in under 2 minutes.
- **Prefer this for validating code changes.**

### 3. Run the full unit test suite

```bash
mvn test
```

- Runs all automatically discovered `*Test` classes that are not excluded by Surefire (see exclusion table below).
- `*IT` classes are intentionally not discovered by Surefire's default test naming patterns. This keeps integration,
  AI, and introduction-video tests separate from unit-test execution.

The ER diagram test writes to `../kassandra.wiki/entity-relationship-diagram.svg` by default. Override with
`-Der.diagram.output=test-results/entity-relationship-diagram.svg` when the sibling wiki is not available.

### 4. Run a specific test class

```bash
mvn test -Dtest="ProductApiTest,GanttTest"
```

Run headless integration tests, unit tests, and combined JaCoCo coverage with Docker and Chrome:

```bash
mvn verify -P integration-test -Dselenium.headless=true -Der.diagram.output=test-results/entity-relationship-diagram.svg
```

Failsafe discovers integration tests by its default naming patterns. The `integration-test` profile excludes tests
that require external AI services or interactive recording, plus `GenerateDefaultAvatarIT` while its Spring context
fails to start. `TtsCacheManagerIT` runs without external services.

### 5. Production build (Vaadin frontend bundled)

```bash
mvn -B package -P production -DskipTests
```

### 6. Site / coverage report

```bash
mvn jacoco:report site -DskipTests
```

Coverage report lands in `target/site/jacoco/jacoco.xml`.

To collect TypeScript coverage from Chrome-based unit and integration tests as well:

```bash
mvn verify -P integration-test,frontend-coverage -Dfrontend.coverage=true -Dselenium.headless=true -Der.diagram.output=test-results/entity-relationship-diagram.svg
npm run coverage:frontend
```

The coverage profile instruments the static frontend modules only for that build. The report includes unvisited
executable TypeScript files, and is written to `target/frontend-coverage/report/` as LCOV and HTML. This profile
should not be combined with the production profile; rebuild normally before running or packaging the application.
The report command fails if no browser coverage was collected.

### 7. Code formatting check

```bash
mvn spotless:check
```

Apply formatting:

```bash
mvn spotless:apply
```

- Java: Eclipse formatter config must be present at `eclipse-formatter.xml` in the repo root (referenced in `pom.xml`).
  If missing, `spotless:apply` will fail.
- TypeScript (`src/main/frontend/**/*.ts|.tsx`): Prettier 3.3.3, config at `.prettierrc.json`.

---

## Continuous Integration (GitHub Actions)

Workflow: `.github/workflows/maven-build.yml` – triggered on push/PR to `main`.

Steps (in order):

1. Checkout + configure Maven settings for GitHub Packages (`settings.xml` written dynamically).
2. Set up JDK 25 (Temurin) with Maven cache.
3. Set up Chrome stable + note that WebDriverManager handles ChromeDriver.
4. Configure Testcontainers (`testcontainers.reuse.enable=true`).
5. **`mvn -B package --file pom.xml -DskipTests`** – build only.
6. **`mvn verify -P integration-test,frontend-coverage -Dfrontend.coverage=true`** – run tests with Java and browser TypeScript coverage.
7. Generate the JaCoCo report and the TypeScript LCOV/HTML reports.
8. Upload Java and TypeScript coverage separately to Codecov; publish TypeScript coverage in the GitHub job summary.
9. Publish Surefire and Failsafe JUnit XML reports.
10. Upload test artifacts (including the ER diagram), recordings, screenshots, and reports with 7-day retention.

**Secrets required:** `PACKAGES_TOKEN` (GitHub Packages), `CODECOV_ORG_TOKEN`.

---

## Test Tags

Tests are categorized using JUnit 5 `@Tag` annotations. Understanding these tags is critical for knowing what can run
where.

| Tag                 | Can run in CI | External dependency                       | Description                                                                                                                                                                                                                                                                           |
|---------------------|:-------------:|-------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `UnitTest`          |    ✅ Yes     | None (in-memory H2, `@WithMockUser`)      | Self-contained tests. All `rest/api/*ApiTest` classes, SVG chart tests (`GanttTest`, `BurndownTest`, `LegacyCalendarTest`), date-util tests, profiler tests.                                                                                                                          |
| `IntegrationUiTest` | ✅ Yes | Docker, Chrome, Keycloak Testcontainer | Full-stack Selenium UI tests. The `integration-test` profile discovers eligible integration tests; `mvn test` does not discover `*IT` classes. |
| `AiUnitTest`        | Some tests | Most require LM Studio or AI containers (see below) | `TtsCacheManagerIT` runs in CI without external services; AI tests requiring external services are excluded. |
| `IntroductionVideo` |     ❌ No     | Real desktop browser + TTS containers     | Records introduction videos. Requires a visible browser and running TTS services. All `ui/introduction/*IT` classes.                                                                                                                                                                  |

### External Services Required by `AiUnitTest`

| Service                      | Default URL             | Docker compose location    | Purpose                                                      |
|------------------------------|-------------------------|----------------------------|--------------------------------------------------------------|
| LM Studio (LLM on local GPU) | `http://localhost:1234` | N/A – run manually         | Chat/completion AI for `AiAssistantService*` tests           |
| Chatterbox TTS container     | `http://localhost:4123` | `docker/chatterbox/`       | Text-to-speech for `ChatterboxTTSIT` and introduction videos |
| Index TTS container          | (configured separately) | `docker/index-tts/`        | Alternative TTS engine for `IndexTTSIT`                      |
| Stable Diffusion container   | `http://localhost:7860` | `docker/stable-diffusion/` | Image generation for `StableDiffusionServiceIT`              |

The spoken texts of the introduction videos are cached in `cache/tts/<test class>/`, which is gitignored, too.

Test application contexts use `CacheAwareAvatarService` to reuse successful Stable Diffusion avatars and headers in
`cache/stable-diffusion/<entity name>/`. The directory is gitignored and persists across test runs. Avatar and header
images share the entity folder but have separate parameter manifests: a changed parameter replaces all cached images
of that type without invalidating the other type. Light/dark suffixes distinguish themes that share the same parameter
hash; avatars additionally use full/small suffixes, while each header theme stores one image. A random-seed request reuses its first result, including the actual seed for the matching dark
image. Entity names are sanitized for safe folder names. Explicitly disabled Stable Diffusion still uses the normal
fallback and fallback images are never cached. Direct calls to `StableDiffusionService` and callers that independently
check availability retain their existing behavior.

Start Chatterbox: `cd docker/chatterbox && chatterbox-helper.bat start`
Start Stable Diffusion: `cd docker/stable-diffusion && docker-compose up -d`

V14 introduction videos use Unsloth for agent interactions. Configure `kassandra.unsloth.api-key` in the gitignored
`.demo-local.properties`; V14 reapplies it to the restored test settings, where it is encrypted. Set
`KASSANDRA_INTRODUCTION_VIDEO_AGENT_ENABLED=false` (or JVM property
`kassandra.introduction-video.agent.enabled=false`) to record narration without loading an LLM; this unloads loaded
models and skips agent requests while retaining the normal narration/audio-cache flow. Agent interactions are enabled
by default.

`V14AgentSmokeIT` runs each fixture with and without a response-evaluation advisor. The judge uses a separate context,
the same configured MCP model, and authenticated read-only tools to check answers against application state. It retries
failed evaluations at most twice only when no write or uncertain tool outcome occurred; otherwise it reports the failure
without replaying the request. The judge is not an independent model and can still make mistakes. Set
`-Dkassandra.v14.judge=true` or `-Dkassandra.v14.judge=false` to run only one mode.

The interactive `Demo` defaults to the Unsloth server at `http://127.0.0.1:8888`. Create the gitignored
`.demo-local.properties` file in the project root and set `kassandra.unsloth.api-key` to its API key there;
the file is required even when using another provider. Override the server root with
`KASSANDRA_UNSLOTH_BASE_URL` and, when needed, the model IDs with `KASSANDRA_AI_INSIGHTS_MODEL`,
`KASSANDRA_AI_MCP_MODEL`, and `KASSANDRA_AI_FILTER_MODEL`. `KASSANDRA_AI_PROVIDER` can select another provider.
To chat with Claude through the local Claude Code CLI, set `kassandra.demo.provider=claude-code` in
`.demo-local.properties` or pass it with `-D`; it takes precedence over `KASSANDRA_AI_PROVIDER`.
`kassandra.claude-code.model` selects `haiku`, `sonnet` (default), `opus` or a full model name.
Set `KASSANDRA_AI_INSIGHTS_REASONING_EFFORT`, `KASSANDRA_AI_MCP_REASONING_EFFORT`, and
`KASSANDRA_AI_FILTER_REASONING_EFFORT` to the exact reasoning-effort values accepted by those models. Each defaults to
`low`; set one to an empty value to use that model's default.
These settings are read when the test context starts; the demo database is separate from the application's database.

### Keycloak in `IntegrationUiTest`

All `IntegrationUiTest` classes extend `AbstractKeycloakUiTestUtil`, which automatically:

- Starts a Keycloak Testcontainer (`quay.io/keycloak/keycloak:24.0.1`) before the Spring context.
- Loads the realm from `src/test/resources/keycloak/project-hub-realm.json`.
- Allocates a random server port stored in system property `test.server.port`.

No manual Keycloak setup is needed for `IntegrationUiTest`.

---

## Tests – What Is Excluded from Standard `mvn test`

The following are explicitly excluded from Surefire in `pom.xml` and **must not** be run in CI:

| Exclusion pattern                                                                                                    | Reason                                                     |
|----------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------|
| `**/LegacyGanttTest.java`                                                                                            | Missing reference files not available in CI                |
| `**/ai/**/Test*.java`, `**/ai/**/*Test.java`, `**/ai/**/*Tests.java`, `**/ai/**/*TestCase.java`, `**/ai/**/*IT.java` | Tagged `AiUnitTest` – requires LLM / GPU / AI containers   |
| `**/introduction/*Video.java`, `**/introduction/*IT.java`                                                            | Tagged `IntroductionVideo` – requires real desktop browser |
| `**/GenerateScreenshotsIT.java`                                                                                      | Records screenshots and waits for user interaction         |
| `**/ui/Demo.java`                                                                                                    | Interactive demo                                           |

---

## Architecture Notes

All design documents can be found in `../kassandra.wiki/`.

- **Data model hierarchy:** `Product → Version → Feature → Sprint → Task/Story → Worklog`
- **REST API base path:** `/api` — each resource has its own controller and client stub.
- **Vaadin UI base path:** `/ui/*` (configured via `vaadin.url-mapping`).
- **Security:** Spring Security with OIDC. `SecurityConfig` configures the filter chain; `OidcSecurityConfig` /
  `OidcApiSecurityConfig` handle UI vs API paths. Tests use `@WithMockUser` and in-memory security.
- **Test database:** In-memory H2 (`jdbc:h2:mem:testdb`) with `create-drop` DDL. `AbstractTestUtil.beforeEach()`
  truncates all tables before each test using `SET REFERENTIAL_INTEGRITY FALSE`.
- **Keycloak UI tests:** `AbstractKeycloakUiTestUtil` starts a Keycloak Testcontainer (
  `quay.io/keycloak/keycloak:24.0.1`) with the realm from `src/test/resources/keycloak/project-hub-realm.json` and
  allocates a random port before the Spring context starts.
- **AI features:** `AiAssistantService` (in `ai/mcp/`) is the central AI service. It uses Spring AI's native `@Tool`
  annotation on dedicated tool beans (`ProductTools`, `ProductAclTools`, `UserTools`, `UserGroupTools`, `VersionTools`,
  `FeatureTools`, `SprintTools`) wired together via `AugmentedToolCallbackProvider` for per-call inner-thought
  reasoning. Each tool bean delegates to a corresponding `*ApiAdapter` (also in `ai/mcp/api/`) which calls the REST API
  using the current user's OIDC token via `AuthenticationProvider`. `ApiConfiguration` is a `@Configuration` class that
  wires up the `*ApiAdapter` beans. `AgentThinking` is a record injected as an extra argument by
  `AugmentedToolCallbackProvider` to capture the model's inner reasoning. `QueryResult` carries the final text response
  together with a list of `ThinkingStep` records for UI display. `SessionToolActivityContext` /
  `ToolActivityContextHolder` stream per-step activity messages to the UI. The OpenAI Java SDK expects a `/v1` base
  path; the configured server URL is extended with that path when the chat model is created.
- **Lombok:** Used extensively (`@Getter`, `@Setter`, `@Slf4j`, etc.). The compiler plugin configures it as an
  annotation processor path – do not add it as a regular dependency.
- **SVG Charts:** Generated server-side with Apache Batik 1.20 and compared against reference files in
  `test-reference-results/` during chart regression tests.

---

## Configuration Files

| File                                            | Purpose                                                                |
|-------------------------------------------------|------------------------------------------------------------------------|
| `pom.xml`                                       | All dependencies, plugins, profiles (`production`, `integration-test`) |
| `src/main/resources/application.properties`     | Runtime settings (H2 file DB, OIDC, AI endpoint, Vaadin)               |
| `src/test/resources/application.properties`     | Test overrides (in-memory H2, headless Vaadin, OIDC stubs)             |
| `src/test/resources/.testcontainers.properties` | `testcontainers.reuse.enable=true`                                     |
| `.prettierrc.json`                              | Prettier config: `singleQuote`, `printWidth=120`, `bracketSameLine`    |
| `eclipse-formatter.xml`                         | Eclipse Java formatter rules (referenced by Spotless)                  |
| `vite.config.ts` / `vite.generated.ts`          | Vaadin Vite bundler config                                             |
| `tsconfig.json`                                 | TypeScript compiler config for frontend code                           |
| `.github/workflows/maven-build.yml`             | CI pipeline definition                                                 |

---

## Common Pitfalls

- **`eclipse-formatter.xml` must exist** at repo root for `spotless:check` / `spotless:apply` to succeed on Java files.
- **`-Xshare:off`** is passed to Surefire via `argLine` to avoid JVM class sharing issues with Java 25.
- **Test isolation:** Each test extends `AbstractTestUtil` (or a subclass), which truncates all H2 tables in
  `@BeforeEach`. If you add a new test that needs data, do not rely on data left by a previous test.
- **Port allocation in Keycloak tests:** The server port is allocated before the Spring context starts using a
  `ServerSocket` in a static initializer in `AbstractKeycloakUiTestUtil`. The port is stored as system property
  `test.server.port`.
- **Vaadin dev mode:** `vaadin.devmode.devTools.enabled=false` is set in test `application.properties` to prevent the
  Vaadin dev server from starting during tests.
- **Running the application locally:** Default port `8080`. H2 file DB at `./db`. Vaadin UI at
  `http://localhost:8080/ui/`. Requires a running OIDC provider or a stub.
