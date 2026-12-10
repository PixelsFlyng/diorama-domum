package dev.dioramadomum;

import com.mojang.blaze3d.systems.RenderSystem;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/**
 * Mide cuánto se ve de cada componente de un bloque de Domum: pide los quads del modelo real con un
 * material "testigo" distinto por componente y los pasa por el raster. Solo en el hilo principal.
 */
final class SondaDomum {
    private static final String PROPIEDADES = "com.ldtteam.domumornamentum.client.model.properties.ModProperties";
    private static final String DATOS = "com.ldtteam.domumornamentum.client.model.data.MaterialTextureData";
    private static final Direction[] DIRECCIONES = {null, Direction.DOWN, Direction.UP,
            Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    private static final Map<BlockState, Optional<Raster.Proporciones>> CACHE = new ConcurrentHashMap<>();
    private static final AvisoUnico AVISO = new AvisoUnico(Enganche.LOG::warn);

    private record Preparada(ModelProperty<Object> propiedad, Constructor<?> datos, Block[] testigos) {}

    private static volatile Preparada preparada;
    /** Nombres de sprite de los testigos; se calculan con los modelos ya horneados y se olvidan al recargar. */
    private static volatile ResourceLocation[] nombres;

    private SondaDomum() {}

    @SuppressWarnings("unchecked")
    static void preparar() throws ReflectiveOperationException {
        ClassLoader cl = SondaDomum.class.getClassLoader();
        Field campo = Class.forName(PROPIEDADES, false, cl).getField("MATERIAL_TEXTURE_PROPERTY");
        if (!Modifier.isStatic(campo.getModifiers())) throw new NoSuchFieldException("MATERIAL_TEXTURE_PROPERTY no es estático");
        Object propiedad = campo.get(null);
        if (!(propiedad instanceof ModelProperty<?>)) throw new NoSuchFieldException("MATERIAL_TEXTURE_PROPERTY no es un ModelProperty");
        Constructor<?> datos = Class.forName(DATOS, false, cl).getConstructor(Map.class);

        DyeColor[] colores = DyeColor.values();
        Block[] testigos = new Block[colores.length];
        for (int i = 0; i < colores.length; i++) {
            ResourceLocation id = ResourceLocation.withDefaultNamespace(colores[i].getName() + "_concrete");
            testigos[i] = BuiltInRegistries.BLOCK.get(id);
            if (testigos[i] == Blocks.AIR) throw new ClassNotFoundException("no existe " + id);
        }
        preparada = new Preparada((ModelProperty<Object>) propiedad, datos, testigos);
    }

    /** Si preparar() falló: la sonda queda apagada y se usa el material principal. */
    static void noDisponible(Throwable causa) {
        if (AVISO.avisar(Enganche.PREFIJO + "no pude preparar la sonda del modelo de Domum (" + causa
                + "); en los bloques de varios materiales uso el material principal.")) {
            Enganche.LOG.debug(Enganche.PREFIJO + "detalle del aviso de la sonda", causa);
        }
    }

    /** Proporciones visibles de cada componente, o null si no se pueden medir (se usa el principal). */
    static Raster.Proporciones proporciones(BlockState estado, List<?> componentes) {
        Optional<Raster.Proporciones> guardado = CACHE.get(estado);
        if (guardado != null) return guardado.orElse(null);
        Preparada p = preparada;
        if (p == null || !RenderSystem.isOnRenderThread() || componentes.size() > p.testigos().length) return null;

        Raster.Proporciones medidas = null;
        String motivo;
        long inicio = System.nanoTime();
        try {
            if (Enganche.simulacion() == Simulacion.FALLA_SONDA) throw new IllegalStateException("falla de sonda simulada");
            medidas = medir(p, estado, componentes);
            motivo = medidas == null ? "no se vio ningún componente" : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            motivo = e.toString();
            Enganche.LOG.debug(Enganche.PREFIJO + "falla de la sonda en " + estado, e);
        }
        if (medidas == null) {
            CACHE.put(estado, Optional.empty());
            AVISO.avisar(Enganche.PREFIJO + "no pude medir el modelo de " + BuiltInRegistries.BLOCK.getKey(estado.getBlock())
                    + " (" + motivo + "); en esos bloques uso el material principal.");
            return null;
        }
        CACHE.put(estado, Optional.of(medidas));
        Enganche.LOG.debug("{}sonda {} arriba={} costado={} ms={}", Enganche.PREFIJO, estado,
                Arrays.toString(medidas.arriba()), Arrays.toString(medidas.costado()),
                String.format(Locale.ROOT, "%.2f", (System.nanoTime() - inicio) / 1e6));
        return medidas;
    }

    static void vaciar() {
        CACHE.clear();
        nombres = null;
    }

    private static Raster.Proporciones medir(Preparada p, BlockState estado, List<?> componentes)
            throws ReflectiveOperationException {
        ResourceLocation[] sprites = nombresDeTestigos(p);
        Map<ResourceLocation, Block> texturas = new HashMap<>();
        for (int i = 0; i < componentes.size(); i++) texturas.put(LectorDomum.idDe(componentes.get(i)), p.testigos()[i]);
        ModelData md = ModelData.builder().with(p.propiedad(), p.datos().newInstance(texturas)).build();

        BakedModel modelo = Minecraft.getInstance().getModelManager().getBlockModelShaper().getBlockModel(estado);
        List<Raster.Cara> caras = new ArrayList<>();
        for (Direction dir : DIRECCIONES) {
            for (BakedQuad quad : modelo.getQuads(estado, dir, RandomSource.create(42L), md, null)) {
                Raster.Cara cara = cara(quad, sprites, componentes.size());
                if (cara != null) caras.add(cara);
            }
        }
        Raster.Proporciones medidas = Raster.medir(caras, componentes.size(), Raster.LADO);
        double total = 0;
        for (double v : medidas.arriba()) total += v;
        for (double v : medidas.costado()) total += v;
        return total > 0 ? medidas : null;
    }

    private static Raster.Cara cara(BakedQuad quad, ResourceLocation[] sprites, int componentes) {
        int[] v = quad.getVertices();
        if (v.length < 4 * IQuadTransformer.STRIDE) return null;
        float[] xyz = new float[12];
        for (int i = 0; i < 4; i++) {
            int base = i * IQuadTransformer.STRIDE + IQuadTransformer.POSITION;
            for (int k = 0; k < 3; k++) xyz[i * 3 + k] = Float.intBitsToFloat(v[base + k]);
        }
        ResourceLocation sprite = quad.getSprite().contents().name();
        int componente = -1;
        for (int i = 0; i < componentes; i++) {
            if (sprites[i].equals(sprite)) {
                componente = i;
                break;
            }
        }
        return new Raster.Cara(componente, xyz);
    }

    private static ResourceLocation[] nombresDeTestigos(Preparada p) {
        ResourceLocation[] n = nombres;
        if (n != null) return n;
        var shaper = Minecraft.getInstance().getModelManager().getBlockModelShaper();
        n = new ResourceLocation[p.testigos().length];
        for (int i = 0; i < n.length; i++) {
            n[i] = shaper.getBlockModel(p.testigos()[i].defaultBlockState()).getParticleIcon(ModelData.EMPTY).contents().name();
        }
        if (new HashSet<>(Arrays.asList(n)).size() != n.length) {
            throw new IllegalStateException("dos testigos comparten sprite " + Arrays.toString(n));
        }
        nombres = n;
        return n;
    }
}
