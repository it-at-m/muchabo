# Admin Frontend

## Technology Stack

- Node.js `>=26.13 <27` and npm `>=11.20 <12`
- TypeScript, Vue 3, Vite, and Vuetify
- Vue Router, Pinia, and Vue I18n
- Prettier, ESLint, and `vue-tsc` for code quality and type checking
- Vitest and Vue Test Utils for testing
- OpenAPI Generator for the API client

## Interfaces

The admin backend's OpenAPI specifications in `../admin-backend/api-spec/` generate the
TypeScript API client in `src/api/generated/`. Run `npm run pre-build` to regenerate it;
the build and lint scripts also run this step.
OpenAPI generated code must not be edited manually and must be regenerated when the specification
changes.

## Local Development

The conventional local port is `8081`; deployed configuration is authoritative.

## Frontend Conventions

- Use the Vue Composition API with `<script setup lang="ts">`.
- Use ISO-639-1 JSON files in `locales/` for translations, with German (`de`) as the default.
- Use Vuetify Vite Plugin auto-imports; do not manually import Vuetify components in `<script>`.

## Verification

Run `npm run lint` for the configured Prettier, ESLint, and `vue-tsc` checks, and `npm run test`
for Vitest.

## Container Deployment

The Dockerfile serves the prebuilt `dist/` directory using Red Hat UBI Nginx and the configuration
in `docker/nginx/`. From this directory, build the frontend and image with:

```sh
npm run build
docker build -t muchabo-admin-frontend .
```
