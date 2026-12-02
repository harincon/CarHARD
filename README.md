# CarHARD

**Gestión de órdenes de reparación para un taller automotriz.** El taller registra cada vehículo que ingresa, diagnostica, cotiza y repara; el cliente ve en qué fase va su vehículo y aprueba la cotización desde la web.

![Java 21](https://img.shields.io/badge/Java-21-orange) ![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.2-6DB33F) ![Thymeleaf](https://img.shields.io/badge/Thymeleaf-MVC-005F0F) ![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-336791) ![Bootstrap](https://img.shields.io/badge/Bootstrap-5-7952B3)

Proyecto de Programación en Java — Unidades Tecnológicas de Santander (UTS).

En este proyecto se trabajan: **un flujo de ocho fases con historial, cinco roles con sesión, consultas JPQL con parámetros nombrados, control de concurrencia en la base de datos, generación de PDF con OpenPDF y una interfaz con tema claro y oscuro.**

## Capturas

| Inicio con el perfil de cada usuario | Dashboard del administrador (tema oscuro) |
|---|---|
| ![Inicio](docs/capturas/1-inicio.png) | ![Dashboard](docs/capturas/2-dashboard.png) |

| Órdenes y búsqueda por placa o número | Diagnóstico y cotización del mecánico |
|---|---|
| ![Órdenes](docs/capturas/3-ordenes.png) | ![Diagnóstico](docs/capturas/4-diagnostico.png) |

| El cliente aprueba o rechaza la cotización | Catálogo de repuestos (tema oscuro) |
|---|---|
| ![Cotización](docs/capturas/5-cotizacion.png) | ![Repuestos](docs/capturas/6-repuestos.png) |

## Flujo de una orden

Cada cambio de fase queda en el historial con quién lo hizo y cuándo.

```mermaid
flowchart LR
    A[Recibido] --> B[En diagnóstico]
    B --> C[Revisión técnica]
    C -->|El jefe devuelve| B
    C --> D[Esperando aprobación]
    D -->|El cliente rechaza| X[Cerrada sin reparar]
    D --> E[En reparación]
    E --> F[Prueba de ruta]
    F -->|El jefe devuelve| E
    F --> G[Listo]
    G --> H[Entregado]
```

## Qué hace cada rol

| Rol | Funciones |
|---|---|
| Administrador | Gestiona los usuarios del taller (sus datos y su foto), los catálogos de servicios y repuestos, consulta y busca órdenes y ve el dashboard: órdenes por estado y por mecánico, y valor de las cotizaciones aprobadas del mes |
| Recepcionista | Registra clientes (con sus datos y su foto) y vehículos, abre órdenes, las asigna a un mecánico, busca por placa o número, consulta la hoja de vida de un vehículo y confirma la entrega |
| Mecánico | Consulta sus órdenes, registra el diagnóstico con su cotización, anota el avance de la reparación y la marca como terminada |
| Jefe de Taller | Aprueba el diagnóstico o lo devuelve con una observación, hace la prueba de ruta (aprueba la entrega o devuelve a reparación) y busca órdenes |
| Cliente | Ve la fase de su vehículo y el avance de la reparación, aprueba o rechaza la cotización, descarga el diagnóstico en PDF y ve la hoja de vida de sus vehículos |

Todos entran a un **Inicio con sus datos** (foto, cargo, identificación y contacto), usan un **menú lateral con iconos que se puede contraer** y pueden cambiar entre **tema claro y oscuro**. Los datos personales los cambia el administrador (personal del taller) o la recepcionista (clientes); cada persona cambia solo su clave.

## Decisiones técnicas

**Una sola orden activa por vehículo**, garantizada por un índice único parcial en la base de datos y no solo por validaciones en pantalla:

```sql
CREATE UNIQUE INDEX IF NOT EXISTS uq_orden_activa_por_vehiculo
    ON ordenes_trabajo (id_vehiculo)
    WHERE estado NOT IN ('ENTREGADO', 'CERRADA_SIN_REPARAR');
```

**Dos personas sobre la misma orden a la vez** se atienden una tras otra, porque toda acción que cambia el estado lee la fila con bloqueo:

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("select o from OrdenTrabajo o where o.id = :id")
Optional<OrdenTrabajo> findParaCambiar(@Param("id") Long id);
```

**Búsqueda por placa o número** con JPQL y parámetros nombrados (los comodines del usuario se escapan antes de llegar a la consulta):

```java
@Query("select o from OrdenTrabajo o where upper(o.vehiculo.placa) like :placa escape '!' "
     + "or upper(o.numeroOrden) like :numero escape '!' order by o.fechaIngreso desc")
List<OrdenTrabajo> buscar(@Param("placa") String placa, @Param("numero") String numero);
```

**Número de orden consecutivo (`OT-2026-0001`) sin choques.** Si varias recepcionistas abren órdenes a la vez, la restricción `UNIQUE` rechaza el duplicado y la aplicación recalcula el número y reintenta:

```java
for (int intento = 1; intento <= INTENTOS_NUMERO; intento++) {
    try {
        OrdenTrabajo creada = tx.execute(status -> crear(elegido, motivo, idRecepcionista));
        return "redirect:/recepcion/ordenes";
    } catch (DataIntegrityViolationException e) {
        // el número lo tomó otra recepcionista: se recalcula y se reintenta
    }
}
```

**Foto de perfil**: se valida que sea una imagen de verdad (no se confía en la extensión), se recorta en cuadrado y se guarda reducida a 256 px en la base de datos.

**Solo datos en SQL**: ningún dato de ejemplo se carga desde Java; todo está en `sql/`.

## Tecnologías

Java 21 · Spring Boot 4.1.2 (Spring MVC) · Thymeleaf · Bootstrap 5 · Spring Data JPA · PostgreSQL · OpenPDF · Maven

## Requisitos

- JDK 21
- PostgreSQL 18 (o compatible) en `localhost:5432`

## Cómo ejecutarlo

**1. Crear las bases de datos** (una sola vez):

```bash
psql -U postgres -c "CREATE DATABASE carhard ENCODING 'UTF8' TEMPLATE template0"
psql -U postgres -c "CREATE DATABASE carhard_test ENCODING 'UTF8' TEMPLATE template0"
```

**2. Configurar la contraseña de PostgreSQL.** Copie `.env.example` como `.env` en la raíz del proyecto y escriba su contraseña (el archivo `.env` no se sube al repositorio):

```
DB_PASSWORD=su_contraseña
```

También puede usar la variable de entorno `DB_PASSWORD`. El usuario por defecto es `postgres` (se cambia con `DB_USER`).

**3. Ejecutar:**

```bash
./mvnw spring-boot:run        # En Windows: mvnw.cmd spring-boot:run
```

Abra http://localhost:8099. Las tablas y los datos de ejemplo se crean al arrancar.

En Eclipse: `File > Import > Existing Maven Projects` y luego `Run As > Spring Boot App`.

## Usuarios de prueba

La clave de todos es `CarHARD2026*`.

| Usuario | Rol |
|---|---|
| `admin` | Administrador |
| `recepcionista` | Recepcionista |
| `mecanico`, `mecanico2` | Mecánico |
| `jefe` | Jefe de Taller |
| `cliente.demo`, `cliente.dos`, `cliente.tres`, `cliente.cuatro`, `cliente.cinco` | Cliente |

Los datos de ejemplo traen órdenes en todas las fases, vehículos, un catálogo de 14 servicios y 16 repuestos, y `sql/demo-reset.sql` los devuelve a su estado inicial.

## Estructura

| Carpeta | Contenido |
|---|---|
| `src/` | Código de la aplicación y pruebas |
| `sql/` | `schema.sql` (tablas), `data.sql` (datos base), `data-demo.sql` (datos de ejemplo) y `demo-reset.sql` (reinicia los datos de ejemplo) |
| `docs/capturas/` | Imágenes de este README |

## Pruebas

```bash
./mvnw test
```

Más de 250 pruebas automáticas contra la base de datos `carhard_test`, incluidas pruebas de concurrencia (varias personas actuando a la vez), de permisos por rol y de entradas maliciosas.
