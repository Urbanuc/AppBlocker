#!/usr/bin/env bash
# Applies the migration to a throwaway local PostgreSQL database and runs the
# SQL test-suite. Usage: supabase/tests/run_tests.sh  (needs a local postgres)
set -euo pipefail
DIR="$(cd "$(dirname "$0")" && pwd)"
DB="${NNN_TEST_DB:-nnn_test}"
PSQL=(psql -v ON_ERROR_STOP=1 -q -X -t -o /dev/null)
dropdb --if-exists "$DB" && createdb "$DB"
"${PSQL[@]}" -d "$DB" -f "$DIR/supabase_stubs.sql"
for f in "$DIR"/../migrations/*.sql; do "${PSQL[@]}" -d "$DB" -f "$f"; done
"${PSQL[@]}" -d "$DB" -f "$DIR/nnn_tests.sql"
echo "ALL DATABASE TESTS PASSED"
