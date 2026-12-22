package minivault;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Reads the password file that Chrome, Edge, Firefox and most password managers can export. */
public final class CsvImport {
    /** @param skipped rows with no website or password, or with something that does not fit */
    public record Result(List<Entry> entries, int skipped) {
    }

    private CsvImport() {
    }

    public static Result read(Path file) throws IOException, VaultException {
        if (Files.size(file) > 10_000_000) {
            throw new VaultException("That file is too big to be a password export.");
        }
        String text = Files.readString(file);
        List<List<String>> rows = parse(text.startsWith("\uFEFF") ? text.substring(1) : text);
        List<String> names = rows.isEmpty() ? List.of()
                : rows.get(0).stream().map(name -> name.strip().toLowerCase(Locale.ROOT)).toList();
        int url = find(names, "url", "website", "login_uri", "name", "title");
        int username = find(names, "username", "login_username", "user", "email");
        int password = find(names, "password", "login_password");
        int notes = find(names, "note", "notes");
        int totp = find(names, "totp", "login_totp", "otpauth");
        if (url < 0 || password < 0) {
            throw new VaultException("The first line should name the columns, including url and password.");
        }
        var entries = new ArrayList<Entry>();
        int skipped = 0;
        for (List<String> row : rows.subList(1, rows.size())) {
            if (row.size() == 1 && row.get(0).isBlank()) {
                continue;
            }
            try {
                var plain = new Entry(site(get(row, url)), get(row, username), get(row, password));
                entries.add(new Entry(plain.site(), plain.username(), plain.password(), get(row, notes),
                        get(row, totp), plain.changed()));
            } catch (IllegalArgumentException e) {
                skipped++;
            }
        }
        return new Result(entries, skipped);
    }

    private static int find(List<String> names, String... wanted) {
        for (String name : wanted) {
            if (names.contains(name)) {
                return names.indexOf(name);
            }
        }
        return -1;
    }

    private static String get(List<String> row, int column) {
        return column >= 0 && column < row.size() ? row.get(column) : "";
    }

    /** Turns https://www.shop.example/login?x=1 into shop.example. */
    static String site(String url) {
        try {
            String host = url.contains("://") ? URI.create(url.strip()).getHost() : null;
            return host == null ? url : host.replaceFirst("^www\\.", "");
        } catch (IllegalArgumentException e) {
            return url;
        }
    }

    /** Values can have quotes around them, and may then contain commas, new lines and doubled quotes. */
    static List<List<String>> parse(String text) {
        var rows = new ArrayList<List<String>>();
        var row = new ArrayList<String>();
        var value = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c != '"') {
                    value.append(c);
                } else if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    value.append('"');
                    i++;
                } else {
                    quoted = false;
                }
            } else if (c == '"' && value.isEmpty()) {
                quoted = true;
            } else if (c == ',' || c == '\n') {
                row.add(value.toString());
                value.setLength(0);
                if (c == '\n') {
                    rows.add(List.copyOf(row));
                    row.clear();
                }
            } else if (c != '\r') {
                value.append(c);
            }
        }
        if (!value.isEmpty() || !row.isEmpty()) {
            row.add(value.toString());
            rows.add(List.copyOf(row));
        }
        return rows;
    }
}
