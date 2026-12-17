package one.oth3r.directionhud.common.files;

import java.io.IOException;
import java.nio.file.*;
import java.util.concurrent.ConcurrentHashMap;

/** Never truncate the live file, and never overwrite a document we failed to read. */
public final class JsonStorage {
    private JsonStorage() {}
    private static final java.util.Set<Path> blocked = ConcurrentHashMap.newKeySet();

    public static void loaded(Path path) { blocked.remove(path.toAbsolutePath().normalize()); }
    public static void failed(Path path) { blocked.add(path.toAbsolutePath().normalize()); }

    public static void replace(Path path, String json) throws IOException {
        path = path.toAbsolutePath().normalize();
        if (blocked.contains(path)) throw new IOException("Previous read failed: " + path);
        Files.createDirectories(path.getParent());
        Path tmp = Files.createTempFile(path.getParent(), ".directionhud-", ".tmp");
        try {
            Files.writeString(tmp, json);
            Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
