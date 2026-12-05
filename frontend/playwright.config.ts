import { defineConfig, devices } from '@playwright/test'

// End-to-end tests (docs/architecture/stack.md): Playwright starts the backend from its test classpath and Vite,
// on ports of their own, so they run next to the development servers (18080, 5173).
// Decisions cannot be undone (UC-026), so every run starts both servers and a fresh database: never reuse a server.
const backendPort = 18180
const frontendPort = 5273

export default defineConfig({
  testDir: './e2e',
  // Every test acts on approval requests and users of its own (backend test data), so they run in any order.
  fullyParallel: true,
  use: { baseURL: `http://localhost:${frontendPort}` },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: [
    {
      // TestSyndicateLoanApplication: a Testcontainers PostgreSQL with the migrations and the test data of
      // backend/src/test/resources/db/migration. Needs Docker and JAVA_HOME on JDK 25.
      command: './mvnw -q spring-boot:test-run',
      cwd: '../backend',
      env: { SERVER_PORT: String(backendPort) },
      // A read of the database, so the server counts as up only after the migrations ran.
      url: `http://localhost:${backendPort}/api/dev/acting-users`,
      reuseExistingServer: false,
      timeout: 180_000,
    },
    {
      command: 'npm run dev',
      env: { FRONTEND_PORT: String(frontendPort), BACKEND_URL: `http://localhost:${backendPort}` },
      url: `http://localhost:${frontendPort}`,
      reuseExistingServer: false,
    },
  ],
})
