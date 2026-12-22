package minivault;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Collection;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;

/**
 * Checks passwords against Have I Been Pwned, a free list of passwords from data breaches.
 *
 * The passwords are never sent. Each is turned into a SHA-1 fingerprint, and only the first 5 of its
 * 40 characters are sent. The website replies with every fingerprint that starts the same way,
 * and the comparison is done here. So the website cannot tell which password was checked.
 */
public class LeakChecker {
    /** Gets the list of fingerprints for a 5-character start. */
    interface Source {
        String find(String start) throws IOException, InterruptedException;
    }

    private final Source source;

    LeakChecker(Source source) {
        this.source = source;
    }

    public static LeakChecker online() {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        return new LeakChecker(start -> {
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.pwnedpasswords.com/range/" + start))
                    .timeout(Duration.ofSeconds(15))
                    .header("User-Agent", "mini-vault")
                    .header("Add-Padding", "true") // hides how many matches there were from anyone watching
                    .build();
            HttpResponse<String> reply = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (reply.statusCode() != 200) {
                throw new IOException("The website replied with error " + reply.statusCode() + ".");
            }
            return reply.body();
        });
    }

    /** Returns the passwords that have been leaked. */
    public Set<String> check(Collection<String> passwords) throws IOException, InterruptedException {
        var leaked = new HashSet<String>();
        for (String password : new HashSet<>(passwords)) {
            String print = sha1(password);
            String rest = print.substring(5);
            // Each line is the rest of a fingerprint, then how many times it was seen. Padding lines say 0.
            boolean found = source.find(print.substring(0, 5)).lines()
                    .anyMatch(line -> line.startsWith(rest + ":") && !line.strip().endsWith(":0"));
            if (found) {
                leaked.add(password);
            }
        }
        return leaked;
    }

    private static String sha1(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().withUpperCase().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java version includes SHA-1", e);
        }
    }
}
