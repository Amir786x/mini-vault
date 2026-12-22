package minivault;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Makes random passwords. SecureRandom cannot be predicted, unlike the normal Random. */
public final class PasswordGenerator {
    // Letters and numbers that are easy to mix up, such as O and 0, are left out.
    private static final List<String> GROUPS = List.of(
            "ABCDEFGHJKLMNPQRSTUVWXYZ", "abcdefghijkmnopqrstuvwxyz", "23456789", "!#$%&*+-=?@_");
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordGenerator() {
    }

    public static String generate(int length) {
        if (length < GROUPS.size()) {
            throw new IllegalArgumentException("Too short to include every kind of character.");
        }
        var characters = new ArrayList<Character>();
        for (String group : GROUPS) {
            characters.add(pick(group)); // at least one of each kind
        }
        String all = String.join("", GROUPS);
        while (characters.size() < length) {
            characters.add(pick(all));
        }
        Collections.shuffle(characters, RANDOM);

        var password = new StringBuilder();
        characters.forEach(password::append);
        return password.toString();
    }

    private static char pick(String from) {
        return from.charAt(RANDOM.nextInt(from.length()));
    }
}
