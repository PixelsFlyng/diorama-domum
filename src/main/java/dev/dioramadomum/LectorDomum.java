package dev.dioramadomum;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Lee por reflexión la API pública de Domum y elige el material que se muestra en el mapa. */
final class LectorDomum {
    private static final String BE = "com.ldtteam.domumornamentum.entity.block.IMateriallyTexturedBlockEntity";
    private static final String DATOS = "com.ldtteam.domumornamentum.client.model.data.MaterialTextureData";
    private static final String BLOQUE = "com.ldtteam.domumornamentum.block.IMateriallyTexturedBlock";
    private static final String COMPONENTE = "com.ldtteam.domumornamentum.block.IMateriallyTexturedBlockComponent";
    private static final MethodType OBJETO = MethodType.methodType(Object.class, Object.class);

    /** Todo junto, para que los hilos vean o nada o la API entera. */
    private record Api(Class<?> claseBE, Class<?> claseBloque, MethodHandle getTextureData,
                       MethodHandle getTexturedComponents, MethodHandle getComponents,
                       MethodHandle getMainComponent, MethodHandle getId, MethodHandle getDefault) {}

    private static volatile Api api;

    private LectorDomum() {}

    static void preparar() throws ReflectiveOperationException {
        ClassLoader cl = LectorDomum.class.getClassLoader();
        Class<?> be = Class.forName(BE, false, cl);
        Class<?> datos = Class.forName(DATOS, false, cl);
        Class<?> bloque = Class.forName(BLOQUE, false, cl);
        Class<?> componente = Class.forName(COMPONENTE, false, cl);
        MethodHandles.Lookup l = MethodHandles.publicLookup();
        api = new Api(be, bloque,
                metodo(l, be, "getTextureData", datos),
                metodo(l, datos, "getTexturedComponents", Map.class),
                metodo(l, bloque, "getComponents", Collection.class),
                metodo(l, bloque, "getMainComponent", componente),
                metodo(l, componente, "getId", ResourceLocation.class),
                metodo(l, componente, "getDefault", Block.class));
    }

    private static MethodHandle metodo(MethodHandles.Lookup l, Class<?> clase, String nombre, Class<?> devuelve)
            throws ReflectiveOperationException {
        return l.findVirtual(clase, nombre, MethodType.methodType(devuelve)).asType(OBJETO);
    }

    static boolean esDomum(BlockEntity be) {
        Api a = api;
        return a != null && a.claseBE().isInstance(be);
    }

    @SuppressWarnings("unchecked")
    static BlockState leer(BlockEntity be) {
        if (Enganche.simulacion() == Simulacion.FALLA_LECTURA) throw new IllegalStateException("falla de lectura simulada");
        Api a = Objects.requireNonNull(api, "API de Domum sin preparar");
        BlockState estado = be.getBlockState();
        Block bloque = estado.getBlock();
        if (!a.claseBloque().isInstance(bloque)) return null;

        // Siempre en el orden de getComponents(): es el mismo que usa la sonda.
        List<Object> componentes = new ArrayList<>((Collection<?>) llamar(a.getComponents(), bloque));
        Object datos = llamar(a.getTextureData(), be);
        Map<Object, Object> texturas = datos == null ? null : (Map<Object, Object>) llamar(a.getTexturedComponents(), datos);
        Object principal = ReglaMaterial.componente(llamar(a.getMainComponent(), bloque), componentes);
        if (principal == null) return null;
        Block materialPrincipal = materialDe(a, texturas, principal);

        List<Block> materiales = new ArrayList<>(componentes.size());
        boolean todosIguales = true;
        for (Object c : componentes) {
            Block m = materialDe(a, texturas, c);
            materiales.add(m);
            todosIguales &= Objects.equals(m, materialPrincipal);
        }
        Block elegido = materialPrincipal;
        if (componentes.size() > 1 && !todosIguales) {
            Raster.Proporciones p = SondaDomum.proporciones(estado, componentes);
            elegido = ReglaMaterial.dominante(materiales, p, ReglaMaterial.PESO_ARRIBA, materialPrincipal);
        }
        if (elegido == null) return null;
        BlockState material = elegido.defaultBlockState();   // instancia canónica: Diorama compara por identidad
        return material.isAir() ? null : material;
    }

    static ResourceLocation idDe(Object componente) {
        return (ResourceLocation) llamar(Objects.requireNonNull(api, "API de Domum sin preparar").getId(), componente);
    }

    private static Block materialDe(Api a, Map<Object, Object> texturas, Object componente) {
        Object id = llamar(a.getId(), componente);
        Block porDefecto = (Block) llamar(a.getDefault(), componente);
        return (Block) ReglaMaterial.material(texturas, id, porDefecto);
    }

    private static Object llamar(MethodHandle mh, Object receptor) {
        try {
            return (Object) mh.invokeExact(receptor);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }
}
