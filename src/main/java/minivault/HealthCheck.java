package minivault;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Finds logins whose passwords should be changed, and says why. */
public final class HealthCheck {
    private static final int OLD_YEARS = 3;
    // Words that guessing tools try first. A password built around one is weak however long it looks.
    private static final List<String> COMMON = List.of("password", "passw0rd", "p@ssword", "p@ssw0rd", "qwerty", "azerty",
            "letmein", "welcome", "admin", "iloveyou", "monkey", "dragon", "football", "baseball", "sunshine", "princess",
            "superman", "batman", "liverpool", "arsenal", "chelsea", "summer", "winter", "autumn", "spring", "january",
            "february", "changeme", "secret", "master", "login", "pokemon", "charlie", "michael", "ashley", "123456",
            "abc123", "111111", "000000", "654321", "asdf", "zxcv", "1q2w3e", "q1w2e3");
    private static final String RUNS = "abcdefghijklmnopqrstuvwxyz 0123456789 qwertyuiop asdfghjkl zxcvbnm";

    private HealthCheck() {
    }

    /**
     * Returns the worst problem with each login. A login that is fine is left out.
     *
     * @param leaked passwords already known to be in a data breach
     */
    public static Map<Entry, String> check(List<Entry> entries, Set<String> leaked, LocalDate today) {
        var uses = new HashMap<String, Integer>();
        entries.forEach(entry -> uses.merge(entry.password(), 1, Integer::sum));
        var problems = new HashMap<Entry, String>();
        for (Entry entry : entries) {
            int times = uses.get(entry.password());
            String problem = leaked.contains(entry.password()) ? "Leaked"
                    : bits(entry.password()) < 50 ? "Weak"
                    : times > 1 ? "Used " + times + " times"
                    : entry.changed().isBefore(today.minusYears(OLD_YEARS)) ? "Over " + OLD_YEARS + " years old" : null;
            if (problem != null) {
                problems.put(entry, problem);
            }
        }
        return problems;
    }

    /**
     * Estimates how hard a password is to guess: every extra bit doubles the work. It assumes the
     * characters were chosen at random, then takes marks off for repeats, runs and common words.
     */
    public static double bits(String password) {
        int choices = (password.matches(".*[a-z].*") ? 26 : 0) + (password.matches(".*[A-Z].*") ? 26 : 0)
                + (password.matches(".*[0-9].*") ? 10 : 0) + (password.matches(".*[^A-Za-z0-9].*") ? 33 : 0);
        String lower = password.toLowerCase(Locale.ROOT);
        double length = 0;
        for (int i = 0; i < lower.length(); i++) {
            boolean easy = i > 0 && (lower.charAt(i) == lower.charAt(i - 1) || inRun(lower.substring(i - 1, i + 1)));
            length += easy ? 0.25 : 1;
        }
        for (String word : COMMON) {
            if (lower.contains(word)) {
                length = Math.min(length, password.length() - word.length() + 1.0);
            }
        }
        return length * Math.log(Math.max(choices, 1)) / Math.log(2);
    }

    private static boolean inRun(String pair) {
        return !pair.contains(" ") && (RUNS.contains(pair)
                || RUNS.contains(new StringBuilder(pair).reverse().toString()));
    }

    public static String describe(double bits) {
        return bits < 50 ? "Weak" : bits < 75 ? "Good" : "Strong";
    }
}
