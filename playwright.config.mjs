import { defineConfig } from '@playwright/test';
export default defineConfig({
  testDir: 'tests/site',
  timeout: 30000,
  reporter: [['list']],
  use: {
    // No CI usa o Chromium do Playwright; localmente aceita um Chrome do sistema via CHROME_PATH.
    launchOptions: process.env.CHROME_PATH ? { executablePath: process.env.CHROME_PATH } : {},
    viewport: { width: 412, height: 900 },
    timezoneId: 'America/Sao_Paulo',
    locale: 'pt-BR',
  },
});
