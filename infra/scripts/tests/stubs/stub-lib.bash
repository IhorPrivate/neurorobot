# Shared by the stubs of aws, curl, pg_dump and psql (sourced, not run).
# A stub appends its full command line to $STUB_LOG and answers from files in $STUB_DIR:
#   <key>.<k>        the output of call number k of that key (k = 1, 2, ...; the last file repeats)
#   <key>.<k>.exit   its exit code (default 0)
# A call with no file for its key fails with exit 99 and a message on stderr.

stub_log() { # command name, then its arguments
  printf '%s\n' "$*" >> "${STUB_LOG:?STUB_LOG is not set}"
}

# Copies the content of every file://<path> argument to $STUB_DIR/captured-<n> (n counts over all stubs).
stub_capture_files() {
  local arg path n
  for arg in "$@"; do
    case "$arg" in
      file://*)
        path="${arg#file://}"
        n=$(($(cat "$STUB_DIR/.captured" 2> /dev/null || echo 0) + 1))
        echo "$n" > "$STUB_DIR/.captured"
        cp "$path" "$STUB_DIR/captured-$n"
        ;;
    esac
  done
}

# Sets STUB_FILE to the answer file of the next call of <key> and STUB_CODE to its exit code.
# Returns 1 when no answer file exists for the key.
stub_next() {
  local key="$1" n j
  n=$(($(cat "$STUB_DIR/.n.$key" 2> /dev/null || echo 0) + 1))
  echo "$n" > "$STUB_DIR/.n.$key"
  for ((j = n; j >= 1; j--)); do
    if [[ -e "$STUB_DIR/$key.$j" || -e "$STUB_DIR/$key.$j.exit" ]]; then
      STUB_FILE="$STUB_DIR/$key.$j"
      STUB_CODE=0
      if [[ -e "$STUB_DIR/$key.$j.exit" ]]; then
        STUB_CODE=$(cat "$STUB_DIR/$key.$j.exit")
      fi
      return 0
    fi
  done
  echo "stub: no answer for $key (call $n)" >&2
  return 1
}

# Prints the answer file (if any) and exits with the answer's code.
stub_answer() {
  if ! stub_next "$1"; then
    exit 99
  fi
  if [[ -e "$STUB_FILE" ]]; then
    cat "$STUB_FILE"
  fi
  exit "$STUB_CODE"
}
