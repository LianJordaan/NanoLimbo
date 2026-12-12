package ua.nanit.limbo.world.schematic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.nbt.CompoundBinaryTag;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;

/** One verified, immutable release; no paths or Bukkit objects survive loading. */
public final class LimboWorld {
    public static final int BASE_Y = 64;
    private static final long MAX_MANIFEST = 8L * 1024 * 1024;
    private final StaticSchematic schematic;
    private final Map<Integer, Integer> nativeStates;
    private final double spawnX, spawnY, spawnZ;
    private final float yaw, pitch;
    private final int signTypeId, hangingSignTypeId, nativeStateBits;

    private LimboWorld(StaticSchematic schematic, Map<Integer, Integer> nativeStates,
                       double x, double y, double z, float yaw, float pitch, int nativeStateBits, int signTypeId, int hangingSignTypeId) {
        this.schematic = schematic; this.nativeStates = Map.copyOf(nativeStates);
        this.spawnX = x; this.spawnY = y + BASE_Y; this.spawnZ = z; this.yaw = yaw; this.pitch = pitch;
        this.signTypeId = signTypeId; this.hangingSignTypeId = hangingSignTypeId;
        this.nativeStateBits = nativeStateBits;
    }

    public static LimboWorld load(Path directory) throws IOException {
        Path manifest = directory.resolve("manifest.json"), file = directory.resolve("area.schem");
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(manifest, LinkOption.NOFOLLOW_LINKS) || Files.size(manifest) > MAX_MANIFEST)
            throw new IOException("Invalid Limbo release directory or manifest");
        try {
            JsonObject json = JsonParser.parseString(Files.readString(manifest, StandardCharsets.UTF_8)).getAsJsonObject();
            if (exactInt(json, "schemaVersion") != 1 || !"26.3".equals(json.get("minecraftVersion").getAsString()))
                throw new IllegalArgumentException("Unsupported Limbo release version");
            String expected = json.get("schematicSha256").getAsString();
            if (!expected.matches("[0-9a-f]{64}") || !MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.US_ASCII), sha256(file).getBytes(StandardCharsets.US_ASCII)))
                throw new IllegalArgumentException("Limbo schematic checksum mismatch");
            StaticSchematic schematic = StaticSchematic.load(file);
            if (schematic.dataVersion() != exactInt(json, "dataVersion") || schematic.width() > 128
                    || schematic.height() > 128 || schematic.length() > 128)
                throw new IllegalArgumentException("Incompatible Limbo schematic");
            JsonObject states = json.getAsJsonObject("nativeStates");
            if (states == null || states.size() != schematic.palette().size())
                throw new IllegalArgumentException("Incomplete native state mapping");
            Map<Integer, Integer> ids = new HashMap<>();
            int stateBits = exactInt(json, "nativeStateBits");
            if (stateBits < 9 || stateBits > 20) throw new IllegalArgumentException("Invalid global state width");
            java.util.Set<Integer> unique = new java.util.HashSet<>();
            for (var entry : schematic.palette().entrySet()) {
                int id = exactInt(states, entry.getValue());
                if (id < 0 || id >= (1 << stateBits) || !unique.add(id)) throw new IllegalArgumentException("Invalid native state ID");
                ids.put(entry.getKey(), id);
            }
            for (var entry : schematic.palette().entrySet()) {
                if (entry.getValue().equals("minecraft:air") && ids.get(entry.getKey()) != 0)
                    throw new IllegalArgumentException("Invalid native air mapping");
            }
            for (CompoundBinaryTag sign : schematic.signs()) {
                int[] pos = sign.getIntArray("Pos");
                String block = schematic.palette().get(schematic.block(pos[0], pos[1], pos[2]));
                if (!block.matches("minecraft:[a-z0-9_]*sign(?:\\[.*\\])?"))
                    throw new IllegalArgumentException("Sign data is attached to a non-sign block");
            }
            JsonObject spawn = json.getAsJsonObject("spawn");
            double x = finite(spawn, "x"), y = finite(spawn, "y"), z = finite(spawn, "z");
            double yaw = finite(spawn, "yaw"), pitch = finite(spawn, "pitch");
            if (x < 0 || x >= schematic.width() || z < 0 || z >= schematic.length()
                    || y < 1 || y + 1 >= schematic.height() || yaw < -360 || yaw > 360 || pitch < -90 || pitch > 90)
                throw new IllegalArgumentException("Limbo spawn is outside its safe bounds");
            int sx = (int) Math.floor(x), sy = (int) Math.floor(y), sz = (int) Math.floor(z);
            String floor = schematic.palette().get(schematic.block(sx, sy - 1, sz));
            String feet = schematic.palette().get(schematic.block(sx, sy, sz));
            String head = schematic.palette().get(schematic.block(sx, sy + 1, sz));
            if (isAir(floor) || !isAir(feet) || !isAir(head)) throw new IllegalArgumentException("Unsafe Limbo spawn blocks");
            int signType = exactInt(json, "signTypeId"), hangingType = exactInt(json, "hangingSignTypeId");
            if (signType < 0 || signType > 4096 || hangingType < 0 || hangingType > 4096 || signType == hangingType)
                throw new IllegalArgumentException("Invalid sign type mapping");
            return new LimboWorld(schematic, ids, x, y, z, (float) yaw, (float) pitch, stateBits, signType, hangingType);
        } catch (RuntimeException failure) {
            throw new IOException("Invalid Limbo release: " + failure.getMessage(), failure);
        }
    }

    private static int exactInt(JsonObject object, String key) {
        if (object == null || !object.has(key) || !object.get(key).isJsonPrimitive()
                || !object.get(key).getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException("Missing numeric field");
        return new BigDecimal(object.get(key).getAsString()).intValueExact();
    }
    private static boolean isAir(String name) {
        return "minecraft:air".equals(name) || "minecraft:cave_air".equals(name) || "minecraft:void_air".equals(name);
    }
    private static double finite(JsonObject object, String key) {
        if (object == null || !object.has(key) || !object.get(key).isJsonPrimitive()
                || !object.get(key).getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException("Missing spawn field");
        double value = object.get(key).getAsDouble();
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite spawn");
        return value;
    }
    private static String sha256(Path file) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > StaticSchematic.MAX_COMPRESSED_BYTES)
            throw new IOException("Missing or oversized Limbo schematic");
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(file)) {
                byte[] buffer = new byte[8192];
                for (int n; (n = input.read(buffer)) != -1;) hash.update(buffer, 0, n);
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    public StaticSchematic schematic() { return schematic; }
    public int nativeState(int paletteId) {
        Integer id = nativeStates.get(paletteId);
        if (id == null) throw new IllegalArgumentException("Unknown palette index");
        return id;
    }
    public double spawnX() { return spawnX; }
    public double spawnY() { return spawnY; }
    public double spawnZ() { return spawnZ; }
    public float yaw() { return yaw; }
    public float pitch() { return pitch; }
    public int signTypeId(boolean hanging) { return hanging ? hangingSignTypeId : signTypeId; }
    public int nativeStateBits() { return nativeStateBits; }
    public boolean containsPosition(double x, double y, double z) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && x >= 0 && x < schematic.width() && z >= 0 && z < schematic.length()
                && y >= BASE_Y - 2 && y <= BASE_Y + schematic.height() + 3;
    }
}
