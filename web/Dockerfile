# Build the React app inside Docker (no Node on the host needed), serve it with unprivileged nginx.
FROM node:24-alpine AS build

# Optional root CA of a TLS-inspecting proxy, put in certs/ locally (never committed). Build stage only: it lets npm verify
# downloads behind such a proxy and is not part of the final image. The folder is empty on a normal network.
COPY certs/ /certs/

WORKDIR /build
COPY package.json .
# a hung download fails the build after 20 minutes instead of retrying for hours
RUN if [ -e /certs/corp-ca.crt ]; then export NODE_EXTRA_CA_CERTS=/certs/corp-ca.crt; fi; timeout 1200 npm install --no-audit --no-fund
COPY index.html vite.config.js ./
COPY public public
COPY src src
RUN npm run build

FROM nginxinc/nginx-unprivileged:stable-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /build/dist /usr/share/nginx/html
COPY 40-runtime-config.sh /docker-entrypoint.d/40-runtime-config.sh
USER root
RUN chmod +x /docker-entrypoint.d/40-runtime-config.sh \
 && chown -R 101:0 /usr/share/nginx/html && chmod -R g+rwX /usr/share/nginx/html
USER 101
EXPOSE 8080
