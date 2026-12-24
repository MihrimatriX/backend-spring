#!/bin/bash
# Paketlenmiş uygulamayı gerçek PostgreSQL + Redis + RabbitMQ ile açar ve temel davranışı doğrular.
# Birim testleri H2 kullandığı için göçler ve prod ayarları yalnızca burada sınanır.
#
#   ./mvnw -DskipTests package && bash scripts/boot-check.sh prod|docker
#
# Boş bir veritabanı bekler: DB_HOST, DB_PORT, DB_NAME, DB_USERNAME, DB_PASSWORD ile değiştirilebilir.
set -euo pipefail

PROFILE="${1:?Kullanım: boot-check.sh prod|docker}"
JAR=$(ls target/ecommerce-backend-*.jar | head -n1)
PORT="${PORT:-18080}"
BASE="http://127.0.0.1:$PORT"
LOG="${LOG:-target/boot-check-$PROFILE.log}"
APP_PID=""

export DB_HOST="${DB_HOST:-127.0.0.1}" DB_PORT="${DB_PORT:-5432}" DB_NAME="${DB_NAME:-ecommerce}"
export DB_USERNAME="${DB_USERNAME:-ecommerce_user}" DB_PASSWORD="${DB_PASSWORD:-ci_password}"
export REDIS_HOST="${REDIS_HOST:-127.0.0.1}" REDIS_PORT="${REDIS_PORT:-6379}"
export RABBITMQ_HOST="${RABBITMQ_HOST:-127.0.0.1}" RABBITMQ_PORT="${RABBITMQ_PORT:-5672}"
export LOG_FILE_PATH="target/boot-check-$PROFILE-app.log"

trap '[ -z "$APP_PID" ] || kill "$APP_PID" 2>/dev/null || true' EXIT

fail() {
    echo "HATA: $1"
    tail -n 60 "$LOG" || true
    exit 1
}

start_and_wait() {
    java -jar "$JAR" --server.port="$PORT" "$@" > "$LOG" 2>&1 &
    APP_PID=$!
    for _ in $(seq 1 90); do
        kill -0 "$APP_PID" 2>/dev/null || fail "uygulama açılırken kapandı"
        [ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/actuator/health")" = "200" ] && break
        sleep 1
    done
    # Başlangıç görevleri web sunucusundan sonra çalışır; "Started" satırı onların da bittiğini gösterir.
    for _ in $(seq 1 30); do
        grep -q "Started EcommerceBackendApplication" "$LOG" "$LOG_FILE_PATH" 2>/dev/null && return 0
        kill -0 "$APP_PID" 2>/dev/null || fail "uygulama başlangıç görevlerinde kapandı"
        sleep 1
    done
    fail "/actuator/health 200 dönmedi veya başlangıç tamamlanmadı"
}

login() {
    curl -s -X POST "$BASE/api/auth/login" -H 'Content-Type: application/json' \
        -d "{\"email\":\"$1\",\"password\":\"$2\"}"
}

export SPRING_PROFILES_ACTIVE="$PROFILE"
case "$PROFILE" in
    prod)
        if JWT_SECRET="" timeout 90 java -jar "$JAR" --server.port="$PORT" > "$LOG" 2>&1; then
            fail "JWT_SECRET olmadan açıldı"
        fi
        grep -q "JWT_SECRET" "$LOG" || fail "JWT_SECRET hatası beklenirken başka bir nedenle kapandı"
        echo "✓ JWT_SECRET olmadan açılmıyor"

        export JWT_SECRET="boot-check-$(date +%s)-0123456789abcdefghijklmnop"
        export ADMIN_EMAILS="root@boot-check.test" ADMIN_PASSWORD="boot-check-sifresi"
        start_and_wait
        echo "✓ prod açıldı, /actuator/health 200"

        login admin@example.com admin123 | grep -q INVALID_CREDENTIALS || fail "demo yönetici hesabı prod'da çalışıyor"
        echo "✓ demo yönetici hesabı yok"
        login "$ADMIN_EMAILS" "$ADMIN_PASSWORD" | grep -q '"role":"Admin"' || fail "ADMIN_PASSWORD ile yönetici girişi olmadı"
        echo "✓ ADMIN_EMAILS / ADMIN_PASSWORD ile yönetici girişi"
        curl -s -X POST "$BASE/api/auth/forgot-password" -H 'Content-Type: application/json' \
            -d "{\"email\":\"$ADMIN_EMAILS\"}" | grep -q EMAIL_UNAVAILABLE || fail "SMTP yokken sıfırlama e-postası gönderilmiş gibi görünüyor"
        echo "✓ SMTP yokken şifre sıfırlama 503 EMAIL_UNAVAILABLE"
        ;;
    docker)
        export SPRING_DATASOURCE_URL="jdbc:postgresql://$DB_HOST:$DB_PORT/$DB_NAME"
        export SPRING_DATASOURCE_USERNAME="$DB_USERNAME" SPRING_DATASOURCE_PASSWORD="$DB_PASSWORD"
        export SPRING_DATA_REDIS_HOST="$REDIS_HOST" SPRING_DATA_REDIS_PORT="$REDIS_PORT"
        export SPRING_RABBITMQ_HOST="$RABBITMQ_HOST" SPRING_RABBITMQ_PORT="$RABBITMQ_PORT"
        # Compose'da göçleri ayrı flyway servisi çalıştırır; burada uygulama kendisi çalıştırsın.
        export SPRING_FLYWAY_ENABLED=true
        start_and_wait
        echo "✓ docker açıldı, /actuator/health 200"
        node scripts/contract-smoke.mjs run "$BASE" target/contract-smoke.json
        ;;
    *) fail "bilinmeyen profil: $PROFILE" ;;
esac
