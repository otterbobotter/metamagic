package metamagic.persistence;

import metamagic.world.World;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Save/load of whole persistent worlds (§47). Format is Java serialization of
 * the World object graph — a provisional, delegated choice (§47): simple and
 * lossless for v0.1 (entities, histories, connections, maps, region, clock),
 * to be replaced by a stable versioned format before any world must survive
 * across game versions. Saves are therefore version-fragile by design for now.
 */
public final class FileWorldStore {
    private FileWorldStore() {}

    public static void save(World world, Path path) throws IOException {
        if (path.getParent() != null) Files.createDirectories(path.getParent());
        try (ObjectOutputStream out = new ObjectOutputStream(new BufferedOutputStream(Files.newOutputStream(path)))) {
            out.writeObject(world);
        }
    }

    public static World load(Path path) throws IOException, ClassNotFoundException {
        try (ObjectInputStream in = new ObjectInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            Object obj = in.readObject();
            if (!(obj instanceof World world)) throw new IOException("not a Metamagic world save: " + path);
            world.rebuildIndexes(); // indexes are transient/derived (§8 of AUDIT.md)
            return world;
        }
    }
}
