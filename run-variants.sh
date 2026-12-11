#!/usr/bin/env bash
#
# Runs every variant of Http204ReproServlet over HTTP/2 and prints one line per test.
#
# Usage:  ./run-variants.sh [base-url]
#         base-url defaults to https://localhost:9443
#
# Each curl call sends no Accept-Encoding header and gives up after 15 seconds.
# curl exit code 28 means the request timed out, which is how a hang shows up here.
# The HTTP status can still be printed for a hang, because the headers arrive before the timeout.
#
# -k skips certificate verification because the Liberty keystore is self-signed.
# Only use it for a throwaway local repro.

##
# Note this requires an HTTP/2-capable version of curl.  The version of curl that comes with my Windows
# install does not seem to support HTTP/2, so this is my personal alias, and I'll leave this as a possible
# TODO
##
#alias curl=/c/PF/curl-8.24.0_1-win64-mingw/bin/curl

BASE="${1:-https://localhost:9443}"
TIMEOUT=15

printf '%-26s %-8s %-6s %-7s %s\n' "TEST" "EXIT" "HTTP" "STATUS" "RESULT"

# run_test <name> <curl args...> -- the last argument is the URL path
run_test() {
    local name="$1"; shift
    local path="${!#}"
    local args=("${@:1:$#-1}")

    local out rc version status
    out=$(curl -s -k --http2 --max-time "$TIMEOUT" -o /dev/null \
               -w '%{http_version} %{http_code}' "${args[@]}" "${BASE}${path}")
    rc=$?
    version="${out%% *}"
    status="${out##* }"

    local result
    case "$rc" in
        0)  result="finished" ;;
        28) result="HANG (timeout)" ;;
        *)  result="curl error" ;;
    esac

    printf '%-26s %-8s %-6s %-7s %s\n' "$name" "$rc" "$version" "$status" "$result"
}

# Baselines
run_test "plain (204)"            -X DELETE "/r/plain"
run_test "flush (204)"            -X DELETE "/r/flush"
run_test "flush-stream (204)"     -X DELETE "/r/flush-stream"

# 1. Control: the committed response has a body
run_test "1 body (200)"           -X DELETE "/r/body"

# 2. Empty 201 on POST
run_test "2 flush POST (201)"     -X POST   "/r/flush?status=201"

# 3. Other statuses with an empty, flushed response
run_test "3a flush (200)"         -X DELETE "/r/flush?status=200"
run_test "3b flush (304)"         -X DELETE "/r/flush?status=304"

# 4. Declared zero length, then flush
run_test "4 flush-length (201)"   -X POST   "/r/flush-length"

# 5. Flush, then close the output stream
run_test "5 flush-close (204)"    -X DELETE "/r/flush-close"

# 6. HEAD with flush (-I sends HEAD, so do not combine it with -X)
run_test "6 flush HEAD (204)"     -I        "/r/flush"
