# 构建上下文是仓库根（pnpm workspace 的 lockfile 在根上），见 docker-compose.yml
FROM node:22-slim AS build
WORKDIR /build
RUN corepack enable
COPY . .
RUN pnpm install --frozen-lockfile --filter web-console
WORKDIR /build/apps/web-console
RUN pnpm build

FROM nginx:alpine
COPY --from=build /build/apps/web-console/dist /usr/share/nginx/html
EXPOSE 80
