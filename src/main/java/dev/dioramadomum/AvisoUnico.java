package dev.dioramadomum;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Manda un solo mensaje por sesión; los siguientes se descartan. */
final class AvisoUnico {
    private final Consumer<String> sumidero;
    private final AtomicBoolean avisado = new AtomicBoolean(false);

    AvisoUnico(Consumer<String> sumidero) {
        this.sumidero = Objects.requireNonNull(sumidero, "sumidero");
    }

    /** Solo la primera vez manda el mensaje al sumidero y devuelve true. */
    boolean avisar(String mensaje) {
        if (!avisado.compareAndSet(false, true)) return false;
        sumidero.accept(mensaje);
        return true;
    }

    /** Cuántos mensajes llegaron al sumidero: 0 o 1. */
    int veces() {
        return avisado.get() ? 1 : 0;
    }
}
