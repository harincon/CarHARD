# Imagen de CarHARD para Render (o cualquier servidor con Docker).
# La conexión a la base de datos NO va aquí: se define como variables de entorno en el servicio
# (SPRING_DATASOURCE_URL, DB_USER y DB_PASSWORD).

# ---- Etapa 1: compilar ----
FROM maven:3.9-eclipse-temurin-21 AS compilacion
WORKDIR /app
COPY pom.xml .
COPY sql ./sql
COPY src ./src
# Las pruebas necesitan una base de datos, por eso se ejecutan antes de publicar y no aquí
RUN mvn -B -q clean package -DskipTests

# ---- Etapa 2: ejecutar ----
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --no-create-home carhard
COPY --from=compilacion /app/target/*.jar app.jar
USER carhard

# Hora de Colombia, plantillas en caché y cookie de sesión solo por HTTPS
ENV TZ=America/Bogota \
    SPRING_THYMELEAF_CACHE=true \
    SERVER_SERVLET_SESSION_COOKIE_SECURE=true \
    SERVER_FORWARD_HEADERS_STRATEGY=native

EXPOSE 10000
# Render indica el puerto en la variable PORT
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=70 -jar app.jar --server.port=${PORT:-10000}"]
