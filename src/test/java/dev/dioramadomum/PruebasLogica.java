package dev.dioramadomum;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tests de la lógica pura, sin JUnit. Imprime solo las fallas y una línea final. */
final class PruebasLogica {
    private static int ok;
    private static int fallas;

    private static final int X = 0, Y = 1, Z = 2;
    private static final double TOL = 1e-9;

    public static void main(String[] args) {
        raster();
        dominante();
        componenteYMaterial();
        avisos();
        simulacion();
        System.out.println("pruebas: " + ok + " ok, " + fallas + " fallas");
        if (fallas > 0) System.exit(1);
    }

    // ---- Raster ----

    private static void raster() {
        Raster.Proporciones p = Raster.medir(cubo(0), 1, Raster.LADO);
        afirmar("cubo arriba", cerca(p.arriba()[0], 1, TOL));
        afirmar("cubo costado", cerca(p.costado()[0], 1, TOL));

        List<Raster.Cara> marco = new ArrayList<>();
        double a = 1.0 / 16, b = 15.0 / 16;
        marco.add(plano(1, Y, 1, 1, a, b, a, b));
        marco.add(plano(0, Y, 1, 1, 0, 1, 0, a));
        marco.add(plano(0, Y, 1, 1, 0, 1, b, 1));
        marco.add(plano(0, Y, 1, 1, 0, a, a, b));
        marco.add(plano(0, Y, 1, 1, b, 1, a, b));
        p = Raster.medir(marco, 2, Raster.LADO);
        afirmar("marco plain arriba", iguales(p.arriba(), 60.0 / 256, 196.0 / 256));

        p = Raster.medir(List.of(plano(0, Y, 0.5, 1, 0, 1, 0, 1), plano(1, Y, 1, 1, 0, 0.5, 0, 1)), 2, Raster.LADO);
        afirmar("tapado", iguales(p.arriba(), 0.5, 0.5));

        p = Raster.medir(List.of(plano(1, Y, 1, -1, 0, 1, 0, 1), plano(0, Y, 0, 1, 0, 1, 0, 1)), 2, Raster.LADO);
        afirmar("cara hacia abajo no se ve", iguales(p.arriba(), 1, 0));

        List<Raster.Cara> costados = new ArrayList<>(cubo(0));
        costados.add(plano(1, Z, 1.0 + 1e-3, 1, 0, 0.5, 0, 1));
        p = Raster.medir(costados, 2, Raster.LADO);
        afirmar("costado sur", cerca(p.costado()[1], 128.0 / 1024, TOL));

        Raster.Cara rampa = new Raster.Cara(0, new float[] {0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 0});
        p = Raster.medir(List.of(rampa, plano(1, Y, 0.75, 1, 0, 1, 0, 1)), 2, Raster.LADO);
        afirmar("rampa", iguales(p.arriba(), 0.25, 0.75));

        p = Raster.medir(List.of(), 1, Raster.LADO);
        afirmar("vacío", iguales(p.arriba(), 0) && iguales(p.costado(), 0));

        p = Raster.medir(List.of(plano(0, Y, 0.5, 1, 0, 1, 0, 1), plano(-1, Y, 1, 1, 0, 0.5, 0, 1)), 1, Raster.LADO);
        afirmar("componente -1 tapa sin sumar", iguales(p.arriba(), 0.5));

        p = Raster.medir(List.of(plano(7, Y, 1, 1, 0, 1, 0, 1)), 2, Raster.LADO);
        afirmar("componente fuera de rango cuenta como -1", iguales(p.arriba(), 0, 0));

        List<Raster.Cara> muchas = new ArrayList<>();
        while (muchas.size() <= Raster.MAX_CARAS) muchas.addAll(cubo(0));
        p = Raster.medir(muchas, 1, Raster.LADO);
        afirmar("tope de caras", iguales(p.arriba(), 0) && iguales(p.costado(), 0));

        p = Raster.medir(cubo(0), 1, 0);
        afirmar("lado 0", iguales(p.arriba(), 0));
        p = Raster.medir(cubo(0), 1, Raster.MAX_LADO + 1);
        afirmar("lado enorme", iguales(p.arriba(), 0));
        p = Raster.medir(null, 1, Raster.LADO);
        afirmar("caras null", iguales(p.arriba(), 0));
    }

    /** Cubo entero de un componente, con las seis caras mirando hacia afuera. */
    private static List<Raster.Cara> cubo(int comp) {
        List<Raster.Cara> caras = new ArrayList<>();
        for (int eje = 0; eje < 3; eje++) {
            caras.add(plano(comp, eje, 1, 1, 0, 1, 0, 1));
            caras.add(plano(comp, eje, 0, -1, 0, 1, 0, 1));
        }
        return caras;
    }

    /**
     * Rectángulo en el plano {@code eje = valor}, con la normal hacia {@code signo}.
     * (a0,a1) y (b0,b1) son los rangos de los otros dos ejes, en orden x, y, z.
     */
    private static Raster.Cara plano(int comp, int eje, double valor, int signo,
                                     double a0, double a1, double b0, double b1) {
        int ea = eje == X ? Y : X;
        int eb = eje == Z ? Y : Z;
        double[][] esquinas = {{a0, b0}, {a1, b0}, {a1, b1}, {a0, b1}};
        float[] v = new float[12];
        for (int k = 0; k < 4; k++) {
            v[k * 3 + eje] = (float) valor;
            v[k * 3 + ea] = (float) esquinas[k][0];
            v[k * 3 + eb] = (float) esquinas[k][1];
        }
        // Componente de la normal (v1−v0)×(v2−v0) sobre el eje: si no apunta a "signo", se invierte el orden.
        double ua = v[3 + ea] - v[ea], ub = v[3 + eb] - v[eb];
        double wa = v[6 + ea] - v[ea], wb = v[6 + eb] - v[eb];
        double cruz = ua * wb - ub * wa;
        boolean ciclico = (ea + 1) % 3 == eb;
        if ((ciclico ? cruz : -cruz) * signo < 0) {
            float[] r = new float[12];
            int[] orden = {0, 3, 2, 1};
            for (int k = 0; k < 4; k++) System.arraycopy(v, orden[k] * 3, r, k * 3, 3);
            v = r;
        }
        return new Raster.Cara(comp, v);
    }

    // ---- ReglaMaterial ----

    private static void dominante() {
        double w = ReglaMaterial.PESO_ARRIBA;
        afirmar("marco: centro", "abedul".equals(ReglaMaterial.dominante(List.of("roble_oscuro", "abedul"),
                prop(new double[] {0.234, 0.766}, new double[] {0.531, 0.469}), w, "roble_oscuro")));
        afirmar("mismo material", "piedra".equals(ReglaMaterial.dominante(List.of("piedra", "piedra"),
                prop(new double[] {0.3, 0.7}, new double[] {0.5, 0.5}), w, "otro")));
        afirmar("tejas: techo", "techo".equals(ReglaMaterial.dominante(List.of("techo", "soporte"),
                prop(new double[] {0.6, 0.4}, new double[] {0.3, 0.7}), w, "techo")));
        Raster.Proporciones mitad = prop(new double[] {0.5, 0.5}, new double[] {0.5, 0.5});
        afirmar("empate: respaldo", "b".equals(ReglaMaterial.dominante(List.of("a", "b"), mitad, w, "b")));
        afirmar("empate sin respaldo: índice menor",
                "a".equals(ReglaMaterial.dominante(List.of("a", "b"), mitad, w, "c")));
        afirmar("p null", "r".equals(ReglaMaterial.dominante(List.of("a"), null, w, "r")));
        afirmar("materiales null", "r".equals(ReglaMaterial.dominante(null, mitad, w, "r")));
        afirmar("largos distintos", "r".equals(ReglaMaterial.dominante(List.of("a"), mitad, w, "r")));
        afirmar("todo en 0", "r".equals(ReglaMaterial.dominante(List.of("a", "b"),
                prop(new double[] {0, 0}, new double[] {0, 0}), w, "r")));
    }

    private static Raster.Proporciones prop(double[] arriba, double[] costado) {
        return new Raster.Proporciones(arriba, costado);
    }

    private static void componenteYMaterial() {
        afirmar("componente: principal", "p".equals(ReglaMaterial.componente("p", List.of("a"))));
        afirmar("componente: primero", "a".equals(ReglaMaterial.componente(null, List.of("a", "b"))));
        afirmar("componente: lista vacía", ReglaMaterial.componente(null, List.<String>of()) == null);
        afirmar("componente: lista null", ReglaMaterial.componente(null, null) == null);

        Map<String, String> texturas = new HashMap<>();
        texturas.put("techo", "azul");
        texturas.put("vacío", null);
        afirmar("material: presente", "azul".equals(ReglaMaterial.material(texturas, "techo", "def")));
        afirmar("material: ausente", "def".equals(ReglaMaterial.material(texturas, "otro", "def")));
        afirmar("material: mapa null", "def".equals(ReglaMaterial.material(null, "techo", "def")));
        afirmar("material: id null", "def".equals(ReglaMaterial.material(Map.of("techo", "azul"), null, "def")));
        afirmar("material: valor null", "def".equals(ReglaMaterial.material(texturas, "vacío", "def")));
    }

    // ---- AvisoUnico, EstadoAddon y Simulacion ----

    private static void avisos() {
        List<String> recibidos = new ArrayList<>();
        AvisoUnico aviso = new AvisoUnico(recibidos::add);
        afirmar("aviso: primero", aviso.avisar("uno"));
        afirmar("aviso: segundo no", !aviso.avisar("dos"));
        afirmar("aviso: uno solo", recibidos.equals(List.of("uno")) && aviso.veces() == 1);

        List<String> log = new ArrayList<>();
        EstadoAddon estado = new EstadoAddon(log::add);
        afirmar("estado: arranca inactivo", !estado.activo() && estado.avisos() == 0);
        estado.activar();
        afirmar("estado: activar", estado.activo());
        boolean primero = estado.desactivar("motivo uno");
        boolean segundo = estado.desactivar("motivo dos");
        afirmar("estado: dos desactivar, un aviso", primero && !segundo && estado.avisos() == 1 && log.size() == 1);
        afirmar("estado: queda inactivo", !estado.activo());
        estado.activar();
        estado.desactivar("motivo tres");
        afirmar("estado: apaga siempre", !estado.activo() && log.size() == 1);
    }

    private static void simulacion() {
        afirmar("sim: sin-enganche", Simulacion.leer("sin-enganche", false) == Simulacion.SIN_ENGANCHE);
        afirmar("sim: falla-lectura", Simulacion.leer("falla-lectura", false) == Simulacion.FALLA_LECTURA);
        afirmar("sim: falla-sonda", Simulacion.leer("falla-sonda", false) == Simulacion.FALLA_SONDA);
        afirmar("sim: producción", Simulacion.leer("sin-enganche", true) == Simulacion.NINGUNA);
        for (String valor : Arrays.asList(null, "", "SIN-ENGANCHE", " sin-enganche", "otra")) {
            afirmar("sim: inválido «" + valor + "»", Simulacion.leer(valor, false) == Simulacion.NINGUNA);
        }
    }

    // ---- mini runner ----

    private static void afirmar(String nombre, boolean condicion) {
        if (condicion) {
            ok++;
        } else {
            fallas++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static boolean cerca(double a, double b, double tol) {
        return Math.abs(a - b) <= tol;
    }

    private static boolean iguales(double[] real, double... esperado) {
        if (real == null || real.length != esperado.length) return false;
        for (int i = 0; i < esperado.length; i++) if (!cerca(real[i], esperado[i], TOL)) return false;
        return true;
    }
}
