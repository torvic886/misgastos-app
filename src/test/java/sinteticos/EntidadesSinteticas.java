package sinteticos;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Entidades solo para pruebas (ModoSoloConsultaTest). Están fuera de com.misgastos para que la prueba de
 * esquema no las tome como tablas del programa.
 */
public final class EntidadesSinteticas {

    private EntidadesSinteticas() {
    }

    @Entity(name = "NotaSintetica")
    @Table(name = "nota_sintetica")
    public static class Nota {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        public Long id;
        public String texto;
    }

    @Entity(name = "LogSintetico")
    @Table(name = "auditoria_logs")
    public static class Log {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        public Long id;
        public String detalle;
    }
}
