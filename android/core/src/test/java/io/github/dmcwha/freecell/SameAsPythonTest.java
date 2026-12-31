package io.github.dmcwha.freecell;

import static org.junit.jupiter.api.Assertions.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Compares with what the Python version did. See android/make_vectors.py. */
class SameAsPythonTest {
    private static List<String> lines(String name) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                SameAsPythonTest.class.getResourceAsStream("/" + name),
                StandardCharsets.UTF_8))) {
            return reader.lines().toList();
        }
    }

    @Test
    void deals() throws IOException {
        List<String> lines = lines("deals.txt");
        assertTrue(lines.size() > 150);
        for (String line : lines) {
            String[] parts = line.split(" ", 2);
            assertEquals(parts[1], Deals.deal(Integer.parseInt(parts[0])).toString());
        }
    }

    @Test
    void games() throws IOException {
        Game game = null;
        boolean auto = false;
        int checked = 0;
        int number = 0;
        for (String line : lines("games.txt")) {
            number++;
            String where = "line " + number;
            String[] parts = line.split(" ", 2);
            String rest = parts.length > 1 ? parts[1] : "";
            switch (parts[0]) {
                case "game" -> {
                    String[] words = rest.split(" ");
                    game = new Game(Deals.deal(Integer.parseInt(words[0])));
                    auto = words[1].equals("auto");
                }
                case "play" -> game.play(Move.parse(rest), auto);
                case "undo" -> game.undo();
                case "redo" -> game.redo();
                case "position" -> assertEquals(rest, game.position().toString(), where);
                case "legal" -> {
                    String legal = game.position().legalMoves().stream()
                            .map(Move::toString).sorted().collect(Collectors.joining(" "));
                    assertEquals(rest, legal, where);
                    checked++;
                }
                case "safe" -> {
                    Move safe = AutoPlay.nextSafeMove(game.position());
                    assertEquals(rest, safe == null ? "-" : safe.toString(), where);
                }
                case "count" -> {
                    String cards = game.automaticCards().stream()
                            .map(Cards::name).collect(Collectors.joining());
                    assertEquals(rest,
                            game.moveCount() + " " + (cards.isEmpty() ? "-" : cards), where);
                }
                default -> fail("unknown line: " + line);
            }
        }
        assertTrue(checked > 1000);
    }

    @Test
    void solutions() throws IOException {
        List<String> lines = lines("solutions.txt");
        for (int i = 0; i < lines.size(); i += 4) {
            Position start = Boards.parsePosition(lines.get(i).substring("start ".length()));
            int limit = Integer.parseInt(lines.get(i + 1).substring("limit ".length()));
            Solver.Result result = new Solver().maxPositions(limit).solve(start);
            String where = "line " + (i + 1);
            assertEquals(lines.get(i + 2),
                    "answer " + result.status() + " " + result.positions(), where);
            assertEquals(lines.get(i + 3), "moves " + result.moves().stream()
                    .map(Move::toString).collect(Collectors.joining(" ")), where);
        }
        assertTrue(lines.size() > 150);
    }
}
