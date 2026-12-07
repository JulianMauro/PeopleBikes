# Lighthouse

Corrida del 7/12/2026, 01:44:03 contra http://localhost, con `npx playwright test -c lighthouse.config.ts` (Lighthouse 13.7.0).
Celular: la emulación por defecto de Lighthouse (pantalla de 412 px, red y CPU simuladas lentas). Escritorio: su configuración de escritorio.

| Pantalla | Formato | Rendimiento | Accesibilidad | Buenas prácticas | SEO |
|---|---|---|---|---|---|
| /login | celular | 100 | 100 | 100 | 100 |
| /login | escritorio | 100 | 100 | 100 | 100 |
| /register | celular | 100 | 100 | 100 | 100 |
| /register | escritorio | 100 | 100 | 100 | 100 |
| / | celular | 100 | 100 | 96 | 100 |
| / | escritorio | 100 | 100 | 96 | 100 |
| /estaciones | celular | 100 | 100 | 100 | 100 |
| /estaciones | escritorio | 100 | 100 | 100 | 100 |
| /mapa | celular | 100 | 100 | 100 | 100 |
| /mapa | escritorio | 100 | 100 | 100 | 100 |
| /planes | celular | 100 | 100 | 100 | 100 |
| /planes | escritorio | 100 | 100 | 100 | 100 |
| /tickets | celular | 100 | 100 | 100 | 100 |
| /tickets | escritorio | 100 | 100 | 100 | 100 |
| /cuenta | celular | 100 | 100 | 100 | 100 |
| /cuenta | escritorio | 100 | 100 | 100 | 100 |
| /admin | celular | 100 | 100 | 100 | 100 |
| /admin | escritorio | 100 | 100 | 100 | 100 |
| /admin/estaciones | celular | 100 | 100 | 100 | 100 |
| /admin/estaciones | escritorio | 100 | 100 | 100 | 100 |
| /admin/flota | celular | 100 | 100 | 100 | 100 |
| /admin/flota | escritorio | 97 | 100 | 100 | 100 |
| /admin/movimientos | celular | 100 | 100 | 100 | 100 |
| /admin/movimientos | escritorio | 100 | 100 | 100 | 100 |
| /admin/pagos | celular | 100 | 100 | 100 | 100 |
| /admin/pagos | escritorio | 100 | 100 | 100 | 100 |
| /admin/usuarios | celular | 100 | 100 | 100 | 100 |
| /admin/usuarios | escritorio | 100 | 100 | 100 | 100 |
| /admin/reportes/operacion | celular | 98 | 100 | 100 | 100 |
| /admin/reportes/operacion | escritorio | 100 | 100 | 100 | 100 |
| **Mínimo** | | **97** | **100** | **96** | **100** |

## Auditorías de accesibilidad que no pasaron

Ninguna.
