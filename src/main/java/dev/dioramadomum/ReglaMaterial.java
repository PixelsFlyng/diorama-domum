package dev.dioramadomum;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Elige el componente principal, el material de un componente y el material que más se ve. Puro. */
final class ReglaMaterial {
    static final double PESO_ARRIBA = 0.7;
    private static final double EMPATE = 1e-9;

    private ReglaMaterial() {}

    /** El principal si no es null; si no, el primero de {@code todos}; null si {@code todos} es null o vacía. */
    static <C> C componente(C principal, Collection<? extends C> todos) {
        if (principal != null) return principal;
        if (todos == null || todos.isEmpty()) return null;
        return todos.iterator().next();
    }

    /** {@code texturas.get(id)} si hay; si no, {@code porDefecto}. */
    static <K, V> V material(Map<K, ? extends V> texturas, K id, V porDefecto) {
        if (texturas == null || id == null) return porDefecto;
        V valor = texturas.get(id);
        return valor != null ? valor : porDefecto;
    }

    /**
     * El material de mayor puntaje: suma de pesoArriba·arriba[i] + (1−pesoArriba)·costado[i] sobre sus componentes.
     * En un empate gana el respaldo si está entre los empatados; si no, el de índice menor.
     */
    static <V> V dominante(List<? extends V> materiales, Raster.Proporciones p, double pesoArriba, V respaldo) {
        if (materiales == null || p == null || p.arriba() == null || p.costado() == null) return respaldo;
        int n = materiales.size();
        if (p.arriba().length != n || p.costado().length != n) return respaldo;

        List<V> distintos = new ArrayList<>();
        List<Double> puntajes = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            V m = materiales.get(i);
            if (m == null) continue;
            double puntaje = pesoArriba * p.arriba()[i] + (1 - pesoArriba) * p.costado()[i];
            int k = distintos.indexOf(m);
            if (k < 0) {
                distintos.add(m);
                puntajes.add(puntaje);
            } else {
                puntajes.set(k, puntajes.get(k) + puntaje);
            }
        }

        double max = Double.NEGATIVE_INFINITY;
        for (double s : puntajes) if (s > max) max = s;
        if (!(max > 0)) return respaldo;

        V primero = null;
        for (int k = 0; k < distintos.size(); k++) {
            if (puntajes.get(k) < max - EMPATE) continue;
            if (Objects.equals(distintos.get(k), respaldo)) return respaldo;
            if (primero == null) primero = distintos.get(k);
        }
        return primero;
    }
}
