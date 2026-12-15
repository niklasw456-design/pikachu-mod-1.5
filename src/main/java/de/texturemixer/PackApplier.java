package de.texturemixer;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Erzeugt das Ausgabe-Pack aus der aktuellen Auswahl, aktiviert es ganz oben und lädt die Ressourcen neu. */
public final class PackApplier {
    private PackApplier() {}

    /** Ein Hintergrund-Thread, damit mehrere Anwendungen nacheinander laufen und nie gleichzeitig. */
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "texturemixer-apply");
        t.setDaemon(true);
        return t;
    });

    /**
     * Wie apply(), aber das Ausgabe-Pack wird im Hintergrund gebaut. Nur das Aktivieren und Neuladen
     * läuft danach im Spiel-Thread. So bleibt das Spiel beim Schließen des Menüs flüssig.
     */
    public static void applyAsync() {
        Minecraft client = Minecraft.getInstance();
        Map<String, String> selections = new HashMap<>(MixerConfig.get().selections);
        WORKER.execute(() -> {
            int copied;
            try {
                copied = PackScanner.buildOutput(selections, PackScanner.scan());
            } catch (IOException e) {
                TextureMixerClient.LOGGER.error("Ausgabe-Pack konnte nicht erstellt werden", e);
                return;
            } finally {
                PackScanner.closeCaches();
            }
            final int n = copied;
            client.execute(() -> activate(client, n));
        });
    }

    public static void apply() {
        Minecraft client = Minecraft.getInstance();
        int copied;
        try {
            copied = PackScanner.buildOutput(MixerConfig.get().selections, PackScanner.scan());
        } catch (IOException e) {
            TextureMixerClient.LOGGER.error("Ausgabe-Pack konnte nicht erstellt werden", e);
            return;
        } finally {
            PackScanner.closeCaches(); // geöffnete Zip-Dateien freigeben, das Spiel lädt sie gleich selbst
        }
        activate(client, copied);
    }

    private static void activate(Minecraft client, int copied) {
        PackRepository manager = client.getResourcePackRepository();
        manager.reload();
        String id = "file/" + PackScanner.OUTPUT_NAME;

        List<String> before = new ArrayList<>(client.options.resourcePacks);
        manager.removePack(id);
        if (copied > 0) manager.addPack(id);

        // schreibt options.txt und lädt neu, falls sich die Liste geändert hat
        client.options.updateResourcePacks(manager);
        if (before.equals(client.options.resourcePacks)) {
            client.reloadResourcePacks();
        }
    }
}
