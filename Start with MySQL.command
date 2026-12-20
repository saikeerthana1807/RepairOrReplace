#!/bin/zsh
cd "$(dirname "$0")" || exit 1
if curl -fsS --max-time 2 http://127.0.0.1:8081/api/public/token 2>/dev/null | grep -q '"token"'; then
  open 'http://localhost:8081'
  exit
fi
echo "This starts the MySQL version on port 8081 and creates or updates the repair database on localhost:3306."
read "DB_USER?MySQL username [repair]: "
export DB_USER=${DB_USER:-repair}
read -s "DB_PASSWORD?MySQL password: "
echo
export DB_PASSWORD
export DB_URL='jdbc:mysql://localhost:3306/repair?createDatabaseIfNotExist=true'
(
  for attempt in {1..45}; do
    sleep 1
    if curl -fsS --max-time 2 http://127.0.0.1:8081/api/public/token 2>/dev/null | grep -q '"token"'; then
      open 'http://localhost:8081'
      break
    fi
  done
) &
exec java -jar RepairOrReplace.jar --server.address=127.0.0.1 --server.port=8081
