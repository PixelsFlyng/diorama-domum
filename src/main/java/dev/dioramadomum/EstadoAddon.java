package dev.dioramadomum;

import java.util.function.Consumer;

/** Si el addon está activo. Arranca apagado; al apagarse avisa una sola vez. */
final class EstadoAddon {
    private final AvisoUnico aviso;
    private volatile boolean activo = false;

    EstadoAddon(Consumer<String> avisar) {
        this.aviso = new AvisoUnico(avisar);
    }

    boolean activo() {
        return activo;
    }

    void activar() {
        activo = true;
    }

    /** Apaga siempre; avisa y devuelve true solo la primera vez. */
    boolean desactivar(String motivo) {
        activo = false;
        return aviso.avisar(motivo);
    }

    int avisos() {
        return aviso.veces();
    }
}
