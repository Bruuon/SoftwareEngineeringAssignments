# 前端镜像：Node 构建出 dist，交给 Nginx 托管；/api 与 /uploads 反代到后端容器
FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json* ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

FROM nginx:1.27-alpine
COPY --from=build /app/dist /usr/share/nginx/html
ENV AMAP_KEY="" AMAP_SECURITY_JS_CODE="" NGINX_ENVSUBST_FILTER="^AMAP_(KEY|SECURITY_JS_CODE)$"
COPY nginx.conf /etc/nginx/templates/default.conf.template
EXPOSE 80
