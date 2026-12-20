#!/bin/zsh
cd "$(dirname "$0")" || exit 1
if curl -fsS --max-time 3 http://127.0.0.1:8080/api/public/token | grep -q '"token"'; then
  open 'http://localhost:8080'
  exit
fi
if [[ ! -f RepairOrReplace.jar ]]; then
  echo 'RepairOrReplace.jar is missing. Build with Maven as described in README.md.'
  exit 1
fi
(
  for attempt in {1..40}; do
    sleep 1
    if curl -fsS --max-time 2 http://127.0.0.1:8080/api/public/token 2>/dev/null | grep -q '"token"'; then
      open 'http://localhost:8080'
      break
    fi
  done
) &
exec java -jar RepairOrReplace.jar --spring.profiles.active=local
