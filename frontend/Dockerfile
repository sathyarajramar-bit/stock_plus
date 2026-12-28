# Builds the StockPulse web app and serves it with nginx, which also passes /api and /ws
# on to the backend, so that the browser talks to one origin.
#   docker build -t stockpulse-frontend frontend

FROM node:24-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npx ng build

FROM nginx:1.29-alpine
COPY nginx.conf /etc/nginx/templates/default.conf.template
COPY --from=build /src/dist/stockpulse-web/browser /usr/share/nginx/html
# Where the API is; the nginx image fills it into the template at start-up.
ENV BACKEND_URL=http://backend:8080
# Without this, the template step would also replace nginx's own $variables.
ENV NGINX_ENVSUBST_FILTER=BACKEND_URL
EXPOSE 80
