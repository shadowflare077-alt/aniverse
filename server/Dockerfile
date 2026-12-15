FROM node:24-slim

RUN apt-get update \
  && apt-get install -y --no-install-recommends ffmpeg \
  && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY package*.json ./
RUN npm install --omit=dev --no-audit --no-fund

COPY . .

ENV NODE_ENV=production
ENV DATA_DIR=/app/data
ENV UPLOAD_DIR=/app/storage/uploads
ENV HLS_DIR=/app/storage/hls

RUN mkdir -p /app/data /app/storage/uploads /app/storage/hls

EXPOSE 4000
CMD ["node", "src/index.js"]
