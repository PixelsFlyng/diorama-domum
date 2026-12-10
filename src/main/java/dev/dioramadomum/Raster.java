package dev.dioramadomum;

import java.util.List;

/** Mide cuánto se ve de cada componente de un modelo, desde arriba y desde los cuatro costados. Puro. */
final class Raster {
    static final int LADO = 16;
    static final int MAX_CARAS = 4096;
    static final int MAX_LADO = 64;

    private static final double MIN_NORMAL = 0.01;
    private static final double EMPATE = 1e-5;
    private static final double BORDE = 1e-9;

    /** 4 vértices x,y,z (12 floats) en el orden del BakedQuad; componente -1 = parte sin material (tapa, pero no suma). */
    record Cara(int componente, float[] xyz) {}

    record Proporciones(double[] arriba, double[] costado) {}

    // Una vista: el eje de la profundidad (y de la normal), hacia dónde mira la cara visible y los ejes del plano.
    private record Vista(int ejeNormal, int signo, int ejeU, int ejeV) {}

    private static final Vista ARRIBA = new Vista(1, 1, 0, 2);
    private static final Vista[] COSTADOS = {
        new Vista(2, 1, 0, 1),   // sur: gana la z mayor
        new Vista(2, -1, 0, 1),  // norte: gana la z menor
        new Vista(0, 1, 2, 1),   // este: gana la x mayor
        new Vista(0, -1, 2, 1),  // oeste: gana la x menor
    };

    private Raster() {}

    static Proporciones medir(List<Cara> caras, int componentes, int lado) {
        int n = Math.max(0, componentes);
        double[] arriba = new double[n];
        double[] costado = new double[n];
        if (caras == null || caras.size() > MAX_CARAS || lado < 1 || lado > MAX_LADO) {
            return new Proporciones(arriba, costado);
        }

        // Caras válidas con su normal unitaria; un componente fuera de rango cuenta como -1.
        int validas = 0;
        double[][] vertices = new double[caras.size()][];
        double[][] normales = new double[caras.size()][];
        int[] comps = new int[caras.size()];
        for (Cara c : caras) {
            if (c == null || c.xyz() == null || c.xyz().length < 12) continue;
            double[] v = new double[12];
            for (int k = 0; k < 12; k++) v[k] = c.xyz()[k];
            double[] normal = normal(v);
            if (normal == null) continue;
            vertices[validas] = v;
            normales[validas] = normal;
            comps[validas] = c.componente() >= 0 && c.componente() < n ? c.componente() : -1;
            validas++;
        }

        long[] ganadasArriba = new long[n];
        long cubiertasArriba = contar(ARRIBA, vertices, normales, comps, validas, lado, ganadasArriba);
        long[] ganadasCostado = new long[n];
        long cubiertasCostado = 0;
        for (Vista vista : COSTADOS) {
            cubiertasCostado += contar(vista, vertices, normales, comps, validas, lado, ganadasCostado);
        }
        for (int i = 0; i < n; i++) {
            arriba[i] = cubiertasArriba == 0 ? 0 : (double) ganadasArriba[i] / cubiertasArriba;
            costado[i] = cubiertasCostado == 0 ? 0 : (double) ganadasCostado[i] / cubiertasCostado;
        }
        return new Proporciones(arriba, costado);
    }

    /** Recorre la grilla de una vista; suma en {@code ganadas} y devuelve cuántas celdas tienen alguna cara. */
    private static long contar(Vista vista, double[][] vertices, double[][] normales, int[] comps,
                               int validas, int lado, long[] ganadas) {
        long cubiertas = 0;
        for (int i = 0; i < lado; i++) {
            double u = (i + 0.5) / lado;
            for (int j = 0; j < lado; j++) {
                double v = (j + 0.5) / lado;
                boolean hay = false;
                int ganador = -1;
                double mejor = 0;
                for (int f = 0; f < validas; f++) {
                    if (normales[f][vista.ejeNormal()] * vista.signo() <= MIN_NORMAL) continue;
                    double prof = profundidad(vertices[f], vista, u, v);
                    if (Double.isNaN(prof)) continue;
                    prof *= vista.signo();
                    if (!hay || prof > mejor + EMPATE) {
                        hay = true;
                        mejor = prof;
                        ganador = comps[f];
                    }
                }
                if (!hay) continue;
                cubiertas++;
                if (ganador >= 0) ganadas[ganador]++;
            }
        }
        return cubiertas;
    }

    /** Profundidad de la cara en el punto (u,v) del plano de la vista, o NaN si el punto no cae en la cara. */
    private static double profundidad(double[] p, Vista vista, double u, double v) {
        double d = enTriangulo(p, 0, 1, 2, vista, u, v);
        return Double.isNaN(d) ? enTriangulo(p, 0, 2, 3, vista, u, v) : d;
    }

    private static double enTriangulo(double[] p, int a, int b, int c, Vista vista, double u, double v) {
        int eu = vista.ejeU(), ev = vista.ejeV(), ed = vista.ejeNormal();
        double ua = p[a * 3 + eu], va = p[a * 3 + ev];
        double ub = p[b * 3 + eu], vb = p[b * 3 + ev];
        double uc = p[c * 3 + eu], vc = p[c * 3 + ev];
        double den = (vb - vc) * (ua - uc) + (uc - ub) * (va - vc);
        if (Math.abs(den) < 1e-12) return Double.NaN;
        double l1 = ((vb - vc) * (u - uc) + (uc - ub) * (v - vc)) / den;
        double l2 = ((vc - va) * (u - uc) + (ua - uc) * (v - vc)) / den;
        double l3 = 1 - l1 - l2;
        if (l1 < -BORDE || l2 < -BORDE || l3 < -BORDE) return Double.NaN;
        return l1 * p[a * 3 + ed] + l2 * p[b * 3 + ed] + l3 * p[c * 3 + ed];
    }

    /** Normal unitaria (v1−v0)×(v2−v0), o (v2−v0)×(v3−v0) si la primera es casi cero; null si las dos lo son. */
    private static double[] normal(double[] p) {
        double[] n = cruz(p, 0, 1, 2);
        if (largo(n) < 1e-9) n = cruz(p, 0, 2, 3);
        double l = largo(n);
        if (!(l >= 1e-9)) return null;
        return new double[] {n[0] / l, n[1] / l, n[2] / l};
    }

    private static double[] cruz(double[] p, int o, int a, int b) {
        double ax = p[a * 3] - p[o * 3], ay = p[a * 3 + 1] - p[o * 3 + 1], az = p[a * 3 + 2] - p[o * 3 + 2];
        double bx = p[b * 3] - p[o * 3], by = p[b * 3 + 1] - p[o * 3 + 1], bz = p[b * 3 + 2] - p[o * 3 + 2];
        return new double[] {ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx};
    }

    private static double largo(double[] n) {
        return Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]);
    }
}
