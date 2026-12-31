package io.github.dmcwha.freecell;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SavedGameTest {
    @TempDir Path folder;

    @Test
    void comesBack() throws IOException {
        SavedGame saved = new SavedGame(folder);
        assertNull(saved.load(() -> 0));
        Session s = new Session(77, () -> 0);
        saved.save(s);
        s.play(Move.parse("c0>f0"));
        saved.save(s); // replaces the first
        Session copy = saved.load(() -> 0);
        assertEquals(77, copy.dealNumber());
        assertEquals(s.position(), copy.position());
        try (var files = Files.list(folder)) {
            assertEquals(1, files.count()); // nothing left over
        }
    }

    @Test
    void aDamagedOneIsSetAsideRatherThanLost() throws IOException {
        for (byte[] bad : List.of(new byte[0], "freecell 1\ndeal 1".getBytes(),
                new byte[] {(byte) 0xff, (byte) 0xfe, 0})) {
            Files.write(folder.resolve("game.txt"), bad);
            assertNull(new SavedGame(folder).load(() -> 0));
            assertFalse(Files.exists(folder.resolve("game.txt")));
            assertArrayEquals(bad, Files.readAllBytes(folder.resolve("game.bad")));
        }
    }

    @Test
    void aFailedSaveIsReportedAndKeepsTheOldOne() throws IOException {
        SavedGame saved = new SavedGame(folder);
        saved.save(new Session(5, () -> 0));
        Files.createDirectories(folder.resolve("game.tmp/in-the-way"));
        assertThrows(IOException.class, () -> saved.save(new Session(6, () -> 0)));
        assertEquals(5, saved.load(() -> 0).dealNumber());
    }
}
