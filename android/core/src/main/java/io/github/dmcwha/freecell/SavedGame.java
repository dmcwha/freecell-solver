package io.github.dmcwha.freecell;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.LongSupplier;

/** Keeps the game in progress in a file, so that it survives the app being closed. */
public final class SavedGame {
    private final Path file;
    private final Path fresh;
    private final Path damaged;

    public SavedGame(Path folder) {
        file = folder.resolve("game.txt");
        fresh = folder.resolve("game.tmp");
        damaged = folder.resolve("game.bad");
    }

    /** Replaces the file in one step, so that being closed part way does no harm. */
    public void save(Session session) throws IOException {
        Files.writeString(fresh, session.save());
        Files.move(fresh, file,
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** The saved game with its timer paused, or null if there is none that can be read. */
    public Session load(LongSupplier clock) throws IOException {
        try {
            return Session.load(Files.readString(file), clock);
        } catch (NoSuchFileException e) {
            return null;
        } catch (IllegalArgumentException | java.nio.charset.CharacterCodingException e) {
            Files.move(file, damaged, StandardCopyOption.REPLACE_EXISTING);
            return null;
        }
    }
}
