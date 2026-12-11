FROM node:24.24.0-bookworm-slim
WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci

COPY index.html vite.config.ts tsconfig*.json .oxlintrc.json ./
COPY src ./src
COPY public ./public

CMD ["npm", "run", "dev", "--", "--host", "0.0.0.0", "--strictPort"]