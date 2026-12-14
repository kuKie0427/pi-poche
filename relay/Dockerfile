FROM node:22-alpine AS builder
WORKDIR /app
COPY package.json tsconfig.base.json ./
COPY shared/package.json shared/tsconfig.json ./shared/
COPY relay/package.json relay/tsconfig.json ./relay/
COPY shared/src ./shared/src
COPY relay/src ./relay/src
RUN npm install --workspace=shared --workspace=relay --include-workspace-root=false
RUN npm run build -w shared && npm run build -w relay

FROM node:22-alpine
WORKDIR /app
ENV NODE_ENV=production PORT=8787 HOST=0.0.0.0
COPY --from=builder /app/package.json ./
COPY --from=builder /app/node_modules ./node_modules
COPY --from=builder /app/shared/package.json ./shared/
COPY --from=builder /app/shared/dist ./shared/dist
COPY --from=builder /app/relay/package.json ./relay/
COPY --from=builder /app/relay/dist ./relay/dist
EXPOSE 8787
CMD ["node", "relay/dist/src/index.js"]
