# 0001. Dos microservicios, cada uno con su base de datos

Estado: propuesta · 2026-12-19

## Contexto

El catálogo lo administran las áreas comerciales y cambia poco. Las solicitudes las crean los clientes desde la app y su volumen depende de la demanda. La prueba exige dos microservicios.

## Decisión

Separar productos y solicitudes. Cada uno tiene su propio contenedor de PostgreSQL y ninguno accede a la base del otro.

## Alternativas

- **Un monolito modular:** más simple de operar y con transacciones locales. Para un equipo pequeño sería mi primera opción si la prueba no exigiera microservicios.
- **Dos esquemas en un mismo PostgreSQL:** permitido por la prueba y ahorra un contenedor. Si ese servidor cae, caen los dos servicios.

## Consecuencias

- Cada servicio se despliega, escala y falla por separado.
- No hay llaves foráneas ni transacciones entre las dos bases: la consistencia es eventual.
- Hay más piezas que operar.
