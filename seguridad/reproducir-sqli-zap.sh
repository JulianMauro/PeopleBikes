#!/usr/bin/env bash
# Reproduce a mano la alerta 40018 (SQL Injection) del escaneo activo de ZAP y muestra que es un
# falso positivo. Salida guardada en seguridad/evidencias/zap/falso-positivo-sqli.txt.
#   bash seguridad/reproducir-sqli-zap.sh > seguridad/evidencias/zap/falso-positivo-sqli.txt
set -u
ADM=$(curl -s -H 'Content-Type: application/json' -d '{"email":"admin@mediconecta.com","password":"admin1234"}' http://localhost/api/auth/login | sed -E 's/.*"accessToken":"([^"]+)".*/\1/')
[[ ${#ADM} -gt 100 ]] || { echo "sin token de admin"; exit 1; }
echo "Reproduccion de la alerta 40018 (SQL Injection, boolean) de ZAP - $(date -u +%Y-%m-%dT%H:%M:%SZ)"
echo "Cada par manda la condicion verdadera y la falsa. Si hubiera inyeccion, las respuestas serian distintas."
echo
probar() { # ruta campo valor
  local cuerpo
  # Escapado JSON de las comillas dobles, como las manda ZAP en el cuerpo.
  local v=${3//\"/\\\"}
  local -a auth=()
  [[ $1 == /api/usuarios ]] && auth=(-H "Authorization: Bearer $ADM")
  if [[ $2 == dni ]]; then cuerpo="{\"nombre\":\"John Doe\",\"apellido\":\"John Doe\",\"email\":\"zap-sqli-$RANDOM$RANDOM@grupo3.test\",\"password\":\"ClaveSegura123\",\"dni\":\"$v\",\"telefono\":\"1\",\"rol\":\"CLIENTE\"}"
  else cuerpo="{\"nombre\":\"John Doe\",\"apellido\":\"John Doe\",\"email\":\"$v\",\"password\":\"ClaveSegura123\",\"rol\":\"CLIENTE\"}"; fi
  printf '%-19s %-5s %-38s -> ' "$1" "$2" "$3"
  curl -s -w ' [%{http_code}]\n' -H 'Content-Type: application/json' ${auth[@]+"${auth[@]}"} -d "$cuerpo" "http://localhost$1" | sed -E 's/.*"detail":"([^"]*)".*\[/\1 [/'
}
for ruta in /api/auth/register /api/usuarios; do
  probar $ruta dni "John Doe' AND '1'='1' -- "
  probar $ruta dni "John Doe' AND '1'='2' -- "
  probar $ruta email "zaproxy@example.com' AND '1'='1' -- "
  probar $ruta email "zaproxy@example.com' OR '1'='1' -- "
  probar $ruta email "zaproxy@example.com AND 1=1 -- "
  probar $ruta email "zaproxy@example.com AND 1=2 -- "
  probar $ruta email "zaproxy@example.com OR 1=1 -- "
  probar $ruta email "zaproxy@example.com OR 1=2 -- "
  # Las variantes con comillas dobles, que usó la corrida final de ZAP.
  probar $ruta dni 'John Doe" AND "1"="1" -- '
  probar $ruta dni 'John Doe" AND "1"="2" -- '
  probar $ruta email 'zaproxy@example.com" AND "1"="1" -- '
  probar $ruta email 'zaproxy@example.com" AND "1"="2" -- '
done
echo
echo "Usuarios con un email o dni con comillas (simples o dobles), AND u OR (los valores de los ataques):"
docker exec mediconecta-postgres psql -U mediconecta -d mediconecta_db -tAc "select count(*) from usuario where email ~ '[''\"=]| AND | OR ' or dni ~ '[''\"=]| AND | OR '" | sed 's/^/  filas: /'
echo
echo "Registro y alta usan existsByEmail/existsByDni de Spring Data: consultas con parametros."
echo "El unico SQL armado con texto en src/main es de arranque (AmpliacionPasswordHash,"
echo "SincronizadorChecksDeEnums) y concatena constantes del codigo, nunca datos de un pedido."
