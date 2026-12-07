#!/usr/bin/env bash
# Scans for known vulnerabilities with the pinned Trivy image.
#
#   trivy-scan.sh fs <dir> <name>       dependencies, direct and transitive (gradle.lockfile)
#   trivy-scan.sh image <tar> <name>    an image saved with `docker save`
#
# Writes <name>.json (the full result), <name>.sarif (for the Security tab) and
# <name>.txt (a table), adds the table to the job summary and fails when a HIGH
# or CRITICAL vulnerability has a fixed version. Accepted findings go to
# .trivyignore with a reason.
set -euo pipefail

kind=$1 target=$2 name=$3
: "${TRIVY_IMAGE:?set TRIVY_IMAGE to a pinned aquasec/trivy image}"
cache="${RUNNER_TEMP:-/tmp}/trivy-cache"
mkdir -p "$cache"

trivy() {
    docker run --rm --user "$(id -u):$(id -g)" \
        -v "$PWD:/src" -w /src -v "$cache:/cache" \
        -e TRIVY_CACHE_DIR=/cache -e TRIVY_NO_PROGRESS=true \
        "$TRIVY_IMAGE" "$@"
}

case $kind in
fs) trivy fs --scanners vuln --format json --output "$name.json" "$target" ;;
image) trivy image --scanners vuln --input "$target" --format json --output "$name.json" ;;
*) echo "unknown kind: $kind" >&2 && exit 2 ;;
esac

trivy convert --format sarif --output "$name.sarif" "$name.json"
trivy convert --format table --output "$name.txt" "$name.json"

blocking=$(jq '[.Results[]?.Vulnerabilities[]?
    | select((.Severity == "HIGH" or .Severity == "CRITICAL") and (.FixedVersion // "") != "")] | length' "$name.json")
total=$(jq '[.Results[]?.Vulnerabilities[]?] | length' "$name.json")
packages=$(jq '[.Results[]?.Packages[]?] | length' "$name.json")
[ -s "$name.txt" ] || echo "No known vulnerabilities in $packages packages." > "$name.txt"

{
    echo "### Trivy $kind scan: $name"
    echo
    echo "Packages: $packages. Vulnerabilities: $total in total, $blocking HIGH or CRITICAL with a fix (these fail the job)."
    echo
    echo '```'
    cat "$name.txt"
    echo '```'
} >> "${GITHUB_STEP_SUMMARY:-/dev/stdout}"

cat "$name.txt"
if [ "$blocking" -gt 0 ]; then
    echo "::error::$blocking HIGH or CRITICAL vulnerabilities have a fix: update the dependency or the base image"
    jq -r '.Results[]? | .Target as $t | .Vulnerabilities[]?
        | select((.Severity == "HIGH" or .Severity == "CRITICAL") and (.FixedVersion // "") != "")
        | "\($t): \(.VulnerabilityID) \(.PkgName) \(.InstalledVersion) -> \(.FixedVersion) (\(.Severity))"' "$name.json"
    exit 1
fi
