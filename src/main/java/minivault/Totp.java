package minivault;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.util.Locale;

/**
 * Makes the 6-digit codes that websites ask for after your password (RFC 6238).
 * The website and this app share a secret, and mix it with the time to get the same code.
 */
public final class Totp {
    public static final int SECONDS = 30;
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private Totp() {
    }

    /** Accepts a secret as websites show it, or a whole otpauth:// link, and returns just the secret. */
    public static String clean(String typed) {
        String secret = typed.strip();
        if (secret.toLowerCase(Locale.ROOT).startsWith("otpauth://")) {
            secret = fromLink(secret);
        }
        secret = secret.replaceAll("[\\s-]", "").replaceAll("=+$", "").toUpperCase(Locale.ROOT);
        if (!secret.isEmpty() && (secret.length() < 16 || secret.length() > 256 || !secret.matches("[A-Z2-7]+"))) {
            throw new IllegalArgumentException("The two-factor secret should be letters and the numbers 2 to 7.");
        }
        return secret;
    }

    private static String fromLink(String link) {
        String secret = "";
        try {
            String query = URI.create(link).getRawQuery();
            for (String part : query == null ? new String[0] : query.split("&")) {
                String[] pair = part.split("=", 2);
                String value = pair.length > 1 ? pair[1].toUpperCase(Locale.ROOT) : "";
                switch (pair[0].toLowerCase(Locale.ROOT)) {
                    case "secret" -> secret = value;
                    case "algorithm" -> require(value.equals("SHA1"));
                    case "digits" -> require(value.equals("6"));
                    case "period" -> require(value.equals("30"));
                    default -> { }
                }
            }
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("That kind of two-factor link is not supported.", e);
        }
        if (secret.isEmpty()) {
            throw new IllegalArgumentException("That two-factor link has no secret in it.");
        }
        return secret;
    }

    private static void require(boolean supported) {
        if (!supported) {
            throw new IllegalArgumentException("unsupported");
        }
    }

    /** @param time seconds since 1970, which is what System.currentTimeMillis() / 1000 gives */
    public static String code(String secret, long time) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1"); // SHA-1 is still safe when used this way
            mac.init(new SecretKeySpec(decode(secret), "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(time / SECONDS).array());
            int start = hash[hash.length - 1] & 0xF;
            int number = ByteBuffer.wrap(hash, start, 4).getInt() & 0x7FFFFFFF;
            return "%06d".formatted(number % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Every Java version includes HmacSHA1", e);
        }
    }

    public static long secondsLeft(long time) {
        return SECONDS - time % SECONDS;
    }

    /** Base32 packs 5 bits into each letter, so 8 letters make 5 bytes. */
    static byte[] decode(String text) {
        var bytes = ByteBuffer.allocate(text.length() * 5 / 8);
        int waiting = 0;
        int bits = 0;
        for (char letter : text.toCharArray()) {
            waiting = waiting << 5 | BASE32.indexOf(letter);
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                bytes.put((byte) (waiting >> bits));
                waiting &= (1 << bits) - 1;
            }
        }
        return bytes.array();
    }
}
