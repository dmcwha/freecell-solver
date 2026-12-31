package io.github.dmcwha.freecell;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StoreTest {
    @TempDir Path folder;

    private Session load() throws IOException {
        return new Store(folder).load("game", text -> Session.load(text, () -> 0));
    }

    @Test
    void comesBack() throws IOException {
        assertNull(load());
        Store store = new Store(folder);
        Session s = new Session(77, () -> 0);
        store.save("game", s.save());
        s.play(Move.parse("c0>f0"));
        store.save("game", s.save()); // replaces the first
        store.save("other", "x");
        assertEquals(77, load().dealNumber());
        assertEquals(s.position(), load().position());
        try (var files = Files.list(folder)) {
            assertEquals(2, files.count()); // nothing left over
        }
    }

    @Test
    void aDamagedOneIsSetAsideRatherThanLost() throws IOException {
        for (byte[] bad : List.of(new byte[0], "freecell 1\ndeal 1".getBytes(),
                new byte[] {(byte) 0xff, (byte) 0xfe, 0})) {
            Files.write(folder.resolve("game.txt"), bad);
            assertNull(load());
            assertFalse(Files.exists(folder.resolve("game.txt")));
            assertArrayEquals(bad, Files.readAllBytes(folder.resolve("game.bad")));
        }
    }

    @Test
    void aFailedSaveIsReportedAndKeepsTheOldOne() throws IOException {
        Store store = new Store(folder);
        store.save("game", new Session(5, () -> 0).save());
        Files.createDirectories(folder.resolve("game.tmp/in-the-way"));
        assertThrows(IOException.class, () -> store.save("game", "new"));
        assertEquals(5, load().dealNumber());
    }
}
