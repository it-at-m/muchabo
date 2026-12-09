# MuChaBo Frontend

## Technology Stack

- Node.js `>=26.13 <27` and npm
- TypeScript, Vue 3, and Vite
- Prettier and `vue-tsc` for code formatting and type checking
- Vitest for testing

## Interfaces

AG-UI is the chosen communication protocol with `muchabo-backend/`.

## Local Development

The conventional local port is `8082`; deployed configuration is authoritative.

## Frontend Conventions

- Use the Vue Composition API with `<script setup lang="ts">`.
- Use ISO-639-1 JSON files in `locales/` for translations, with German (`de`) as the default.
  Translation tooling is not yet configured in the current module.

## Verification

Run `npm run lint` for the configured Prettier and `vue-tsc` checks, and `npm run test` for
Vitest. ESLint is also required by the frontend conventions but is not yet configured in this
module. The planned `webcomponent/` migration must address this gap.

## Container Deployment

The Dockerfile builds the frontend with Node.js and serves the resulting `dist/` directory
using Red Hat UBI Nginx. From this directory, build the image with:

```sh
docker build -t muchabo-frontend .
```

The container listens on port `8080`. The repository's `compose.yaml` maps host port `8081`
to this port; this differs from the conventional local development port above.
