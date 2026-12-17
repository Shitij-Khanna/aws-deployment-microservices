#!/bin/sh
# Runs when the container starts (the nginx image executes /docker-entrypoint.d/*.sh): writes the runtime configuration
# of the front end, so the same image works locally and on AWS. API_BASE_URL is the public address of the gateway.
set -e
printf 'window.APP_CONFIG = { apiBaseUrl: "%s" };\n' "${API_BASE_URL:-}" > /usr/share/nginx/html/config.js
