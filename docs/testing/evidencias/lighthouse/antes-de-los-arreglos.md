# Lighthouse

Corrida del 6/12/2026, 23:39:19 contra http://localhost, con `npx playwright test -c lighthouse.config.ts` (Lighthouse 13.7.0).
Celular: la emulación por defecto de Lighthouse (pantalla de 412 px, red y CPU simuladas lentas). Escritorio: su configuración de escritorio.

| Pantalla | Formato | Rendimiento | Accesibilidad | Buenas prácticas | SEO |
|---|---|---|---|---|---|
| /login | celular | 99 | 100 | 92 | 82 |
| /login | escritorio | 100 | 100 | 92 | 82 |
| /register | celular | 100 | 100 | 92 | 82 |
| /register | escritorio | 100 | 100 | 92 | 82 |
| / | celular | 100 | 100 | 92 | 82 |
| / | escritorio | 100 | 100 | 92 | 82 |
| /estaciones | celular | 98 | 100 | 92 | 82 |
| /estaciones | escritorio | 100 | 100 | 92 | 82 |
| /mapa | celular | 99 | 100 | 92 | 82 |
| /mapa | escritorio | 100 | 100 | 92 | 82 |
| /planes | celular | 82 | 98 | 92 | 82 |
| /planes | escritorio | 95 | 100 | 92 | 82 |
| /tickets | celular | 99 | 100 | 92 | 82 |
| /tickets | escritorio | 100 | 100 | 92 | 82 |
| /cuenta | celular | 82 | 100 | 92 | 82 |
| /cuenta | escritorio | 92 | 100 | 92 | 82 |
| /admin | celular | 100 | 100 | 92 | 82 |
| /admin | escritorio | 100 | 100 | 92 | 82 |
| /admin/estaciones | celular | 99 | 100 | 92 | 82 |
| /admin/estaciones | escritorio | 100 | 100 | 92 | 82 |
| /admin/flota | celular | 98 | 100 | 92 | 82 |
| /admin/flota | escritorio | 96 | 100 | 92 | 82 |
| /admin/movimientos | celular | 99 | 100 | 92 | 82 |
| /admin/movimientos | escritorio | 100 | 100 | 92 | 82 |
| /admin/pagos | celular | 99 | 100 | 92 | 82 |
| /admin/pagos | escritorio | 100 | 100 | 92 | 82 |
| /admin/usuarios | celular | 96 | 100 | 92 | 82 |
| /admin/usuarios | escritorio | 100 | 100 | 92 | 82 |
| /admin/reportes/operacion | celular | 98 | 97 | 92 | 82 |
| /admin/reportes/operacion | escritorio | 100 | 97 | 92 | 82 |
| **Mínimo** | | **82** | **97** | **92** | **82** |

## Auditorías de accesibilidad que no pasaron

- heading-order: Heading elements are not in a sequentially-descending order
- color-contrast: Background and foreground colors do not have a sufficient contrast ratio.
