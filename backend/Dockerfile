FROM node:22-slim

WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY tsconfig.json ./
COPY src ./src
RUN npm run build && npm prune --omit=dev

ENV PORT=8080
ENV HOST=0.0.0.0
EXPOSE 8080

CMD ["npm", "start"]
