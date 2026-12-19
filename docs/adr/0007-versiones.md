# 0007. Java 21 y Spring Boot 3.5

Estado: propuesta · 2026-12-19

## Contexto

La prueba exige Java 17 o superior y Spring Boot 3.

## Decisión

Java 21 y Spring Boot 3.5.16, la última versión de la línea 3. Spring Boot administra las versiones de las demás dependencias.

## Alternativas

- **Java 25:** también compatible con Spring Boot 3.5. Java 21 tiene soporte de largo plazo, está más extendido y el proyecto no usa nada que requiera una versión posterior.
- **Spring Boot 4:** es la línea vigente, pero no cumple el requisito.

## Consecuencias

- El soporte gratuito de Spring Boot 3.5 terminó el 30 de junio de 2026. En un proyecto real planificaría la migración a Spring Boot 4.
