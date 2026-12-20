# Etapa 1: compila. Trae Maven, así que quien instala no necesita tener Java.
FROM maven:3.9-eclipse-temurin-21 AS compilacion
WORKDIR /app
COPY pom.xml .
COPY src ./src
# La caché guarda las librerías entre compilaciones. Las pruebas corren aparte: necesitan Docker.
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn --batch-mode --no-transfer-progress package -Dmaven.test.skip=true

# Etapa 2: la imagen final solo lleva Java y el programa compilado.
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=compilacion /app/target/solicitudes-1.0.0.jar app.jar
# El programa no corre como administrador del contenedor.
RUN useradd --system --no-create-home banco
USER banco
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
