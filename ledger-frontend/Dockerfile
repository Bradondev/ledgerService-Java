# --- Build stage ---
FROM node:22-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
RUN npm run build

# --- Serve stage ---
FROM nginx:alpine
# The image's entrypoint renders /etc/nginx/templates/*.template into conf.d with envsubst.
COPY nginx.conf.template /etc/nginx/templates/default.conf.template
COPY --chmod=755 15-normalize-service-urls.envsh /docker-entrypoint.d/
COPY --from=build /app/dist /usr/share/nginx/html
# Defaults match docker-compose; Render overrides PORT and the two service URLs.
ENV PORT=80 \
    USER_SERVICE_URL=http://user-service:8081 \
    LEDGER_SERVICE_URL=http://backend:8080
EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
