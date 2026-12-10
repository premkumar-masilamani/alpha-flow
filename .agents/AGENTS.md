# AGENTS.md

## Commands
```bash
# Start Postgres container + run migrations + seed data
make run_database

# Connect to psql inside the running DB container
make connect_database

# Start Spring Boot backend with continuous live reload
make run_backend

# Install dependencies and start Vite frontend dev server
make run_frontend

# Run tests and static analysis
make test
make lint
```

## Boundaries

### Always do
- Read the corresponding `.agents/AGENTS.md` file inside the `backend/`, `frontend/`, or `database/` submodules before modifying their files.
- Fail fast immediately on startup or invocation if any required configuration, environment variable, or parameter is missing or unexpanded (e.g. `${VAR}`).
- Use `org.apache.commons.lang3.StringUtils` for string blank/empty checks in the backend rather than custom string utility classes.
- Declare pure defined constants (values defined in one place) in `UPPER_SNAKE_CASE` (and as `static final` in Java); exclude loggers and variables initialized from `application.properties` or environment configuration.

### Ask first
- Modifying scheduled core jobs or the downloader frequency/rate-limiting logic.

### Never do
- Commit secrets, private API keys, or `.env` files.
- Apply database migrations (all migrations are strictly manual—never ever apply them).
- Default any variable, configuration property, environment variable, or method/request parameter unless explicitly specified. Silent fallbacks are strictly prohibited.
- Add `isConfigured()` helper methods or runtime configuration presence checks in services; all required environment variables are mandatory at startup.

## Project Structure
```text
backend/           # Spring Boot 4.1 / Java 27 / Gradle
frontend/          # React 19 / Vite / TypeScript / Tailwind
database/          # Postgres 16 / Docker / migrate
docs/pipeline/     # Code-derived pipeline architecture docs & Mermaid flowcharts
.agents/           # Agent rules and context
architecture/      # Visualizer scripts and D2 diagrams
```

## Pipeline Documentation (`docs/pipeline/`)
- Keep the corresponding `docs/pipeline/*.md` guide synchronized whenever pipeline step ordering, ingestion/aggregation logic, S&R algorithms, indicators, or pattern detection rules change in `backend/`.
- Inside GitHub Flavored Markdown tables, write KaTeX absolute value delimiters as `\lvert ... \rvert` rather than raw `|...|` so table cell boundaries are never split, and quote Mermaid node labels containing parentheses, brackets, or operators.
- When you add a new `CandlestickPattern` enum value in `backend/`, also add its entry to `frontend/src/config/candlestickPatterns.ts` (using green/red wording, `body` instead of `real body`, and an SVG `<line` element) and update pattern-count assertions in frontend encyclopedia tests.

## Git Workflow
- **Branch naming**: `feature/[short-desc]` or `fix/[short-desc]`.
- **Commit format**: Imperative mood (e.g. `Add MACD indicator`).
- **PR conventions**: One logical change per PR. Never push directly to main.
