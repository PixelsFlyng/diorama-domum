package dev.dioramadomum;

import java.lang.reflect.Method;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Lo que llaman los mixins, la autoprueba del arranque y el aviso único. Nunca toca el mundo. */
public final class Enganche {
    static final Logger LOG = LoggerFactory.getLogger("Diorama Domum");
    static final String PREFIJO = "[Diorama Domum] ";

    private static final String COPYCATS = "dev.diorama.data.Copycats";
    private static final Simulacion SIMULACION =
            Simulacion.leer(System.getProperty("diorama_domum.simular"), FMLEnvironment.production);
    private static final EstadoAddon ESTADO = new EstadoAddon(motivo ->
            LOG.warn(PREFIJO + motivo + ". El mapa muestra los bloques de Domum como sin el addon."));

    /** Lo pone el mixin de material(): sirve para saber si la inyección se aplicó. */
    private static volatile boolean materialVisto = false;

    private Enganche() {}

    static Simulacion simulacion() {
        return SIMULACION;
    }

    /** Diorama pregunta si hay soporte de "copycats": con Domum cargado, sí. No tira nunca. */
    public static boolean alPreguntarInstalado(boolean original) {
        try {
            ModList mods = ModList.get();
            if (mods != null && mods.isLoaded("domum_ornamentum") && SIMULACION != Simulacion.SIN_ENGANCHE) return true;
        } catch (RuntimeException | LinkageError e) {
            LOG.debug(PREFIJO + "no pude consultar la lista de mods", e);
        }
        return original;
    }

    /** El material de un bloque de Domum, o null para que Diorama siga como siempre. No tira nunca. */
    public static BlockState alPedirMaterial(BlockEntity be) {
        materialVisto = true;
        if (!ESTADO.activo() || be == null) return null;
        try {
            if (!LectorDomum.esDomum(be)) return null;
            return LectorDomum.leer(be);
        } catch (RuntimeException | LinkageError e) {
            desactivar("no pude leer el material de un bloque de Domum ("
                    + e.getClass().getSimpleName() + ": " + e.getMessage() + ")", e);
            return null;
        }
    }

    /** Autoprueba, en el hilo principal: activa el addon solo si todo está en su lugar. */
    static void comprobar() {
        String sinEnganche = "no encontré el punto de enganche en Diorama " + version("diorama");
        if (SIMULACION == Simulacion.SIN_ENGANCHE) {
            desactivar(sinEnganche, null);
            return;
        }
        Class<?> copycats;
        try {
            copycats = Class.forName(COPYCATS, true, Enganche.class.getClassLoader());
        } catch (ReflectiveOperationException | LinkageError e) {
            desactivar(sinEnganche, e);
            return;
        }
        try {
            if (!copycats.getField("INSTALLED").getBoolean(null)) {
                desactivar("Diorama no activó la lectura de materiales", null);
                return;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            desactivar("Diorama no activó la lectura de materiales", e);
            return;
        }
        try {
            Method material = copycats.getMethod("material", BlockEntity.class);
            material.invoke(null, (Object) null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // Solo importa si el mixin corrió: lo que haga Diorama con un null no cuenta.
            LOG.debug(PREFIJO + "la llamada de prueba a Copycats.material terminó con una excepción (esperable)", e);
        }
        if (!materialVisto) {
            desactivar(sinEnganche, null);
            return;
        }
        try {
            LectorDomum.preparar();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            desactivar("no encontré la API de Domum " + version("domum_ornamentum") + " (" + e + ")", e);
            return;
        }
        try {
            SondaDomum.preparar();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            SondaDomum.noDisponible(e);   // no apaga: se usa el material principal
        }
        ESTADO.activar();
        LOG.info(PREFIJO + "activo (Diorama " + version("diorama") + ", Domum " + version("domum_ornamentum") + ")");
    }

    static void desactivar(String motivo, Throwable causa) {
        if (ESTADO.desactivar(motivo) && causa != null) LOG.debug(PREFIJO + "detalle del aviso", causa);
    }

    private static String version(String id) {
        try {
            return ModList.get().getModContainerById(id)
                    .map(c -> c.getModInfo().getVersion().toString()).orElse("?");
        } catch (RuntimeException e) {
            return "?";
        }
    }
}
