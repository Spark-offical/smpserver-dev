package jp.kestrel;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** The validated snapshot that was used to build the embedded resource pack. */
record Catalog(List<Gun> weapons, List<Accessory> attachments) {
    record Gun(String id, String name, String model, String category, String mode, Set<String> slots,
               int capacity, int delayTicks, int reloadTicks, int damage, int pellets,
               float recoil, double hipSpread, double aimSpread, double zoom, boolean scope,
               float tone, boolean starter, int weight) {}
    record Rarity(String name, String color) {}
    record Accessory(String id, String name, String slot, Rarity rarity, Set<String> weapons,
                     int reduction, int weight, int mass) {}

    static final Catalog DATA=read();

    private static Catalog read() {
        var stream=Objects.requireNonNull(Catalog.class.getResourceAsStream("/kestrel-catalog.json"),
                "Missing kestrel-catalog.json");
        try (var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader,Catalog.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
