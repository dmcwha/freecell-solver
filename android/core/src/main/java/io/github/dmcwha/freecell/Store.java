package io.github.dmcwha.freecell;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Function;

/** Keeps named pieces of text in files, so that they survive the app being closed. */
public final class Store {
    private final Path folder;

    public Store(Path folder) {
        this.folder = folder;
    }

    /** Replaces the file in one step, so that being closed part way does no harm. */
    public void save(String name, String text) throws IOException {
        Path fresh = folder.resolve(name + ".tmp");
        Files.writeString(fresh, text);
        Files.move(fresh, folder.resolve(name + ".txt"),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /**
     * What was saved, or null if there is nothing that can be read. Reader throws
     * IllegalArgumentException for nonsense, which is then set aside.
     */
    public <T> T load(String name, Function<String, T> reader) throws IOException {
        Path file = folder.resolve(name + ".txt");
        try {
            return reader.apply(Files.readString(file));
        } catch (NoSuchFileException e) {
            return null;
        } catch (IllegalArgumentException | CharacterCodingException e) {
            Files.move(file, folder.resolve(name + ".bad"), StandardCopyOption.REPLACE_EXISTING);
            return null;
        }
    }
}
