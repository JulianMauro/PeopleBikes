import { defineConfig, devices } from '@playwright/test';
import base from './playwright.config';

/**
 * Chequeo de responsive (punto 38), aparte de los 5 escenarios E2E:
 *   npx playwright test -c responsive.config.ts
 * Recorre las pantallas a 360, 768 y 1280 px de ancho contra la app levantada.
 */
export default defineConfig({
	...base,
	testDir: './responsive',
	reporter: [['list']],
	projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
});
