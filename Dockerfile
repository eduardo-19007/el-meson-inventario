FROM node:22-alpine AS frontend
WORKDIR /web
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /build
COPY pom.xml ./
COPY src/ ./src/
COPY --from=frontend /web/dist/frontend/browser/ ./src/main/resources/static/
RUN mvn -B verify

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 meson
COPY --from=backend --chown=meson:meson /build/target/inventario-0.0.1-SNAPSHOT.jar /app/inventario.jar
USER meson
ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/inventario.jar"]
