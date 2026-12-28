#!/usr/bin/env bash
# Builds and publishes one Docker image. Used by TeamCity (docs/ci.md).
#
#   docker-image.sh nexus backend|frontend   build and push <version>-<build number> (every branch)
#   docker-image.sh ghcr  backend|frontend   push that image as <version> (main only), what production pulls
#
# <version> is the release number shared by backend/pom.xml and frontend/package.json, so one APP_VERSION fits both
# images. A version published to GHCR is never overwritten: to release a change, raise the version.
set -euo pipefail

target=${1:-} module=${2:-}
case "$target:$module" in
  nexus:backend | nexus:frontend | ghcr:backend | ghcr:frontend) ;;
  *) echo "Usage: $0 nexus|ghcr backend|frontend" >&2; exit 2 ;;
esac

root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
# The first <version> in the pom is Spring Boot's (the parent), ours comes after </parent>.
backend_version=$(sed -n '/<\/parent>/,$ s:.*<version>\(.*\)</version>.*:\1:p' "$root/backend/pom.xml" | sed -n 1p)
frontend_version=$(sed -n 's/^  "version": "\(.*\)",$/\1/p' "$root/frontend/package.json")
version=${backend_version%-SNAPSHOT}

if [[ ! $version =~ ^[0-9]+\.[0-9]+\.[0-9]+$ || $version != "$frontend_version" ]]; then
  echo "Versions must match: backend '$backend_version', frontend '$frontend_version'" >&2
  exit 1
fi

name=wishka-$module
nexus_image=${NEXUS_REGISTRY:-localhost:8082}/$name:$version-${BUILD_NUMBER:?set by TeamCity}

if [[ $target == nexus ]]; then
  docker build --label "org.opencontainers.image.version=$version" \
    --label "org.opencontainers.image.revision=${BUILD_VCS_NUMBER:-unknown}" \
    -t "$nexus_image" "$root/$module"
  docker login "${nexus_image%%/*}" -u "$NEXUS_USER" --password-stdin <<<"$NEXUS_PASSWORD"
  docker push "$nexus_image"
  exit
fi

if [[ $backend_version == *-SNAPSHOT ]]; then
  echo "Refusing to release a SNAPSHOT: $backend_version" >&2
  exit 1
fi

ghcr_image=${GHCR_REGISTRY:-ghcr.io/madmatts}/$name:$version
docker login "${ghcr_image%%/*}" -u "$GHCR_USER" --password-stdin <<<"$GHCR_TOKEN"
# `docker manifest inspect` isn't used here: it also says "no such manifest" when it merely can't talk to the registry.
if answer=$(docker pull --quiet "$ghcr_image" 2>&1); then
  echo "$ghcr_image is already published, leaving it as it is. Raise the version to release this change."
  exit
elif ! grep -qiE 'manifest unknown|name unknown|not found' <<<"$answer"; then
  # Not a clear "doesn't exist" (network, permissions): don't risk overwriting a release.
  echo "Can't check $ghcr_image: $answer" >&2
  exit 1
fi
docker tag "$nexus_image" "$ghcr_image"
docker push "$ghcr_image"
