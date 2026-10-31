#!/usr/bin/env bash
# Recreates the throw-away e2e database and prints a fresh admin invite code.
set -euo pipefail
cd "$(dirname "$0")"
REPO="$(cd ../.. && pwd)"
DB="${PGDATABASE:-nnn_e2e}"
dropdb --force --if-exists "$DB" && createdb "$DB"
psql -q -X -v ON_ERROR_STOP=1 -d "$DB" -f "$REPO/supabase/tests/supabase_stubs.sql" >/dev/null
for f in "$REPO"/supabase/migrations/*.sql; do psql -q -X -v ON_ERROR_STOP=1 -d "$DB" -f "$f" >/dev/null 2>&1; done
psql -q -X -v ON_ERROR_STOP=1 -d "$DB" -f setup.sql >/dev/null
mkdir -p files && find files -type f -delete
psql -X -At -d "$DB" -c "select public.create_bootstrap_invite()"
