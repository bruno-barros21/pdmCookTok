FROM node:18-alpine
WORKDIR /app
COPY package.json ./
RUN npm install
COPY index.js ./
RUN mkdir -p /app/uploads
EXPOSE 8080
CMD ["node", "index.js"]
