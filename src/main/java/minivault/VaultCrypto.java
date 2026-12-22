package minivault;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Encrypts the vault using only the encryption built into Java.
 *
 * PBKDF2 turns the master password into a key. It is slow on purpose, so an attacker
 * who steals the file can only try passwords slowly. AES-256 in GCM mode then hides the
 * data and also detects any change to it.
 *
 * File layout: "MVLT1" | PBKDF2 rounds (4 bytes) | salt (16) | nonce (12) | encrypted data
 */
public final class VaultCrypto {
    static final int ROUNDS = 600_000;
    static final int SALT_SIZE = 16;
    private static final int NONCE_SIZE = 12;
    private static final int TAG_BITS = 128;
    private static final byte[] MAGIC = "MVLT1".getBytes(StandardCharsets.US_ASCII);
    private static final int HEADER_SIZE = MAGIC.length + 4 + SALT_SIZE + NONCE_SIZE;
    private static final SecureRandom RANDOM = new SecureRandom();

    private VaultCrypto() {
    }

    /** A key together with the salt that made it. */
    public record Key(SecretKey secret, byte[] salt) {
        @Override
        public String toString() {
            return "Key[hidden]";
        }
    }

    /** What comes out of a vault file. */
    public record Opened(Key key, byte[] data) {
    }

    /** Makes a key for a new vault. A random salt means equal passwords give different keys. */
    public static Key newKey(char[] password) throws VaultException {
        byte[] salt = new byte[SALT_SIZE];
        RANDOM.nextBytes(salt);
        return new Key(derive(password, salt), salt);
    }

    public static byte[] encrypt(byte[] data, Key key) throws VaultException {
        try {
            // GCM is only safe if a nonce is never used twice with one key, so each save makes a new one.
            byte[] nonce = new byte[NONCE_SIZE];
            RANDOM.nextBytes(nonce);
            byte[] header = ByteBuffer.allocate(HEADER_SIZE)
                    .put(MAGIC).putInt(ROUNDS).put(key.salt()).put(nonce).array();
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, key.secret(), nonce, header).doFinal(data);
            return ByteBuffer.allocate(header.length + encrypted.length).put(header).put(encrypted).array();
        } catch (GeneralSecurityException e) {
            throw new VaultException("The vault could not be encrypted.", e);
        }
    }

    public static Opened decrypt(byte[] file, char[] password) throws VaultException {
        if (file.length < HEADER_SIZE + TAG_BITS / 8
                || !Arrays.equals(MAGIC, Arrays.copyOf(file, MAGIC.length))) {
            throw new VaultException("This is not a mini-vault file.");
        }
        byte[] header = Arrays.copyOf(file, HEADER_SIZE);
        ByteBuffer reader = ByteBuffer.wrap(header, MAGIC.length, HEADER_SIZE - MAGIC.length);
        // Checked first, so an edited file cannot make the app hang on a huge number.
        if (reader.getInt() != ROUNDS) {
            throw new VaultException("The file is damaged or was made by a different version.");
        }
        byte[] salt = new byte[SALT_SIZE];
        byte[] nonce = new byte[NONCE_SIZE];
        reader.get(salt).get(nonce);
        try {
            var key = new Key(derive(password, salt), salt);
            byte[] data = cipher(Cipher.DECRYPT_MODE, key.secret(), nonce, header)
                    .doFinal(file, HEADER_SIZE, file.length - HEADER_SIZE);
            return new Opened(key, data);
        } catch (AEADBadTagException e) {
            // GCM cannot tell these two apart, so the message covers both.
            throw new VaultException("Wrong password, or the file has been changed.", e);
        } catch (GeneralSecurityException e) {
            throw new VaultException("The vault could not be opened.", e);
        }
    }

    private static Cipher cipher(int mode, SecretKey key, byte[] nonce, byte[] header)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(header); // the header is not secret, but changes to it are detected too
        return cipher;
    }

    private static SecretKey derive(char[] password, byte[] salt) throws VaultException {
        var spec = new PBEKeySpec(password, salt, ROUNDS, 256);
        try {
            byte[] bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return new SecretKeySpec(bytes, "AES");
        } catch (GeneralSecurityException e) {
            throw new VaultException("The key could not be made.", e);
        } finally {
            spec.clearPassword();
        }
    }
}
