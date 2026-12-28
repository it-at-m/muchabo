FROM docker.io/library/eclipse-temurin:21-jre-noble AS admin-client-generator

# uv downloads the pinned Python interpreter and generator tool in this stage.
# These predefined args let uv use the build host's proxy when one is needed.
COPY --from=ghcr.io/astral-sh/uv:0.11.14 /uv /uvx /bin/
ARG http_proxy
ARG https_proxy
ARG no_proxy

ENV PATH="/root/.local/bin:$PATH"

WORKDIR /workspace

COPY admin-backend/api-spec/admin-backend.yaml admin-backend/api-spec/admin-backend.yaml
COPY muchabo-backend/openapi-generator.json muchabo-backend/openapi-generator.json

WORKDIR /workspace/muchabo-backend

RUN uv python install 3.14 \
    && uv tool install --python 3.14 openapi-generator-cli==7.29.0 \
    && openapi-generator-cli generate -c openapi-generator.json

FROM registry.access.redhat.com/ubi10/ubi-minimal@sha256:370f1ad9dd0476c032fd13e8d62804ae1d076721300eaa28146ca4c9a9fe0686 AS runtime

COPY --from=ghcr.io/astral-sh/uv:0.11.14 /uv /uvx /bin/

ENV UV_PROJECT_ENVIRONMENT=/app/muchabo/.venv
ENV UV_COMPILE_BYTECODE=1
ENV UV_LINK_MODE=copy

WORKDIR /app/muchabo

COPY muchabo-backend/pyproject.toml muchabo-backend/uv.lock ./
COPY --from=admin-client-generator /workspace/muchabo-backend/generated/admin-backend ./generated/admin-backend

RUN --mount=type=cache,target=/root/.cache/uv \
    uv sync --frozen --no-dev --no-install-project

COPY muchabo-backend/ /app/muchabo/

RUN --mount=type=cache,target=/root/.cache/uv \
    uv sync --frozen --no-dev

ARG IMAGE_CREATED="unknown"
ARG IMAGE_REVISION="unknown"
ARG IMAGE_VERSION="unknown"
LABEL org.opencontainers.image.authors="Landeshauptstadt München <opensource@muenchen.de>" \
    org.opencontainers.image.vendor="Landeshauptstadt München" \
    org.opencontainers.image.created="$IMAGE_CREATED" \
    org.opencontainers.image.revision="$IMAGE_REVISION" \
    org.opencontainers.image.version="$IMAGE_VERSION" \
    org.opencontainers.image.url="https://github.com/it-at-m/muchabo" \
    org.opencontainers.image.documentation="https://github.com/it-at-m/muchabo/README.md" \
    org.opencontainers.image.source="https://github.com/it-at-m/muchabo" \
    org.opencontainers.image.licenses="MIT" \
    org.opencontainers.image.title="muchabo-backend" \
    org.opencontainers.image.description="Python backend for Munich Chatbot Framework & Platform"

ENV PATH="/app/muchabo/.venv/bin:$PATH"

# The minimal base image no longer ships useradd, so the unprivileged runtime
# user is registered directly in /etc/passwd (root group, no login shell).
RUN echo 'appuser:x:1001:0::/home/appuser:/bin/false' >> /etc/passwd \
    && chown -R appuser /app

USER appuser

ENTRYPOINT ["/app/muchabo/.venv/bin/python", "main.py"]
