# Contexto del proyecto

MisGastos (`com.misgastos:misgastos-app`) gestiona gastos, presupuesto, personal, programación, nómina, máquinas, contadores, billeteros y clientes. Los usuarios operan desde JavaFX. Los resultados se presentan en pantalla, Excel y PDF.

| Componente | Evidencia |
|---|---|
| Construcción | Java 17, Maven Wrapper 3.9.12. Proyecto `0.0.1-SNAPSHOT`. |
| Declarado en POM | Spring Boot 4.1.2, JavaFX 17.0.9, POI 6.0.0 (desde 2026-12-08), iText 7.2.5. Starters JPA, seguridad y pruebas, dialectos de Hibernate y SQLite JDBC. |
| Resolución histórica observada en fase 2 | Surefire listaba Hibernate 7.4.13.Final, SQLite JDBC 3.53.4.0, HikariCP 7.0.2 y Lombok 1.18.48. Es evidencia de aquella ejecución. |
| Volumen de referencia | 173 fuentes de producción, 16 archivos de pruebas, 37 FXML con controlador y 23 entidades JPA. |
| Organización | `src/main/java/com/misgastos`, `src/main/resources`, `src/test/java` y `documentacion`. |

Fuentes: [POM](../../pom.xml), [Wrapper](../../.mvn/wrapper/maven-wrapper.properties), [estado de la auditoría](12_ESTADO_AUDITORIA.md). Las configuraciones efectivas y dependencias de un paquete distribuido siguen pendientes.
