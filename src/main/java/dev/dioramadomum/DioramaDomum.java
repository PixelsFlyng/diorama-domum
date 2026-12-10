package dev.dioramadomum;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

/** Solo cliente: comprueba el enganche al arrancar y vacía la caché de la sonda al recargar modelos. */
@Mod(value = "diorama_domum", dist = Dist.CLIENT)
public final class DioramaDomum {

    public DioramaDomum(IEventBus modBus) {
        modBus.addListener(FMLClientSetupEvent.class, e -> e.enqueueWork(Enganche::comprobar));
        modBus.addListener(ModelEvent.BakingCompleted.class, e -> SondaDomum.vaciar());
    }
}
