package io.github.dmcwha.freecell;

/** What the player has chosen. */
public final class Settings {
    public enum Theme { SYSTEM, LIGHT, DARK }

    public enum Cards { BASIC, KENNARD, FOMIN }

    /** How often the solution makes a move. */
    public enum Speed {
        SLOW(1200), NORMAL(600), FAST(250);

        public final int millis;

        Speed(int millis) {
            this.millis = millis;
        }
    }

    public boolean autoPlay = true;
    public boolean deadEnds;
    public Theme theme = Theme.SYSTEM;
    public Cards cards = Cards.BASIC;
    public Speed speed = Speed.NORMAL;

    public String save() {
        return "autoPlay " + autoPlay + "\ndeadEnds " + deadEnds + "\ntheme " + theme
                + "\ncards " + cards + "\nspeed " + speed + "\n";
    }

    /** Reads what save() wrote, ignoring any part that makes no sense. */
    public static Settings load(String text) {
        Settings settings = new Settings();
        for (String line : text.split("\n")) {
            String[] parts = line.split(" ");
            if (parts.length == 2) {
                try {
                    settings.set(parts[0], parts[1]);
                } catch (IllegalArgumentException e) {
                    // Keep the default.
                }
            }
        }
        return settings;
    }

    private void set(String name, String value) {
        switch (name) {
            case "autoPlay" -> autoPlay = Session.yesOrNo(value);
            case "deadEnds" -> deadEnds = Session.yesOrNo(value);
            case "theme" -> theme = Theme.valueOf(value);
            case "cards" -> cards = Cards.valueOf(value);
            case "speed" -> speed = Speed.valueOf(value);
            default -> { }
        }
    }
}
