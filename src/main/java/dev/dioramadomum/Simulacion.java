package dev.dioramadomum;

/** Fallas simuladas para probar el respaldo. Solo en desarrollo: en la jar entregada siempre es NINGUNA. */
enum Simulacion {
    NINGUNA, SIN_ENGANCHE, FALLA_LECTURA, FALLA_SONDA;

    static Simulacion leer(String valor, boolean produccion) {
        if (produccion || valor == null) return NINGUNA;
        return switch (valor) {
            case "sin-enganche" -> SIN_ENGANCHE;
            case "falla-lectura" -> FALLA_LECTURA;
            case "falla-sonda" -> FALLA_SONDA;
            default -> NINGUNA;
        };
    }
}
