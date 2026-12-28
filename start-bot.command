#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/backend"
# A local development build may already exist on this Mac.
local_build=target/local-bot
if [[ -f "$local_build/campus.jar" && -d "$local_build/lib" ]] &&
   [[ -z "$(find src/main pom.xml -newer "$local_build/campus.jar" -print -quit)" ]]; then
    run_bot=(java -cp "$local_build/campus.jar:$local_build/lib/*" com.campuscompanion.backend.BackendApplication)
else
    run_bot=(./mvnw spring-boot:run)
fi
if [[ -z "${TELEGRAM_BOT_TOKEN:-}" ]]; then
    read -r -s -p 'Встав токен від @BotFather (ввід приховано) і натисни Enter: ' TELEGRAM_BOT_TOKEN
    printf '\n'
fi
export TELEGRAM_BOT_TOKEN
export SPRING_PROFILES_ACTIVE=telegram
exec "${run_bot[@]}"
