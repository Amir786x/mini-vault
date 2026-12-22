package minivault;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;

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
 * Encrypts the vault.
 *
 * Argon2id turns the master password into a key. It is slow and needs a lot of memory on purpose,
 * so an attacker who steals the file can only try passwords slowly, even with graphics cards.
 * AES-256 in GCM mode then hides the data and also detects any change to it.
 *
 * File layout: "MVLT2" | memory in KB (4 bytes) | passes (4) | salt (16) | nonce (12) | encrypted data
 * Version 1 files are the same, but with PBKDF2 rounds (4) in place of the memory and passes.
 */
public final class VaultCrypto {
    static final int MEMORY_KB = 64 * 1024;
    static final int PASSES = 3;
    static final int SALT_SIZE = 16;
    private static final int OLD_ROUNDS = 600_000;
    private static final int NONCE_SIZE = 12;
    private static final int TAG_BITS = 128;
    private static final byte[] MAGIC = "MVLT2".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] OLD_MAGIC = "MVLT1".getBytes(StandardCharsets.US_ASCII);
    static final int HEADER_SIZE = MAGIC.length + 8 + SALT_SIZE + NONCE_SIZE;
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

    /** @param old true if the file was made by version 1, so it should be saved again */
    public record Opened(Key key, byte[] data, boolean old) {
    }

    /** Makes a key for a new vault. A random salt means equal passwords give different keys. */
    public static Key newKey(char[] password) {
        byte[] salt = new byte[SALT_SIZE];
        RANDOM.nextBytes(salt);
        return new Key(argon2(password, salt, MEMORY_KB, PASSES), salt);
    }

    public static byte[] encrypt(byte[] data, Key key) throws VaultException {
        try {
            // GCM is only safe if a nonce is never used twice with one key, so each save makes a new one.
            byte[] nonce = new byte[NONCE_SIZE];
            RANDOM.nextBytes(nonce);
            byte[] header = ByteBuffer.allocate(HEADER_SIZE)
                    .put(MAGIC).putInt(MEMORY_KB).putInt(PASSES).put(key.salt()).put(nonce).array();
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, key.secret(), nonce, header).doFinal(data);
            return ByteBuffer.allocate(header.length + encrypted.length).put(header).put(encrypted).array();
        } catch (GeneralSecurityException e) {
            throw new VaultException("The vault could not be encrypted.", e);
        }
    }

    public static Opened decrypt(byte[] file, char[] password) throws VaultException {
        boolean old = startsWith(file, OLD_MAGIC);
        int headerSize = old ? HEADER_SIZE - 4 : HEADER_SIZE;
        if (file.length < headerSize + TAG_BITS / 8 || !old && !startsWith(file, MAGIC)) {
            throw new VaultException("This is not a mini-vault file.");
        }
        byte[] header = Arrays.copyOf(file, headerSize);
        ByteBuffer reader = ByteBuffer.wrap(header, MAGIC.length, headerSize - MAGIC.length);
        // Checked first, so an edited file cannot make the app hang or run out of memory on a huge number.
        boolean normal = old ? reader.getInt() == OLD_ROUNDS
                : reader.getInt() == MEMORY_KB & reader.getInt() == PASSES;
        if (!normal) {
            throw new VaultException("The file is damaged or was made by a different version.");
        }
        byte[] salt = new byte[SALT_SIZE];
        byte[] nonce = new byte[NONCE_SIZE];
        reader.get(salt).get(nonce);
        try {
            SecretKey secret = old ? pbkdf2(password, salt) : argon2(password, salt, MEMORY_KB, PASSES);
            byte[] data = cipher(Cipher.DECRYPT_MODE, secret, nonce, header)
                    .doFinal(file, headerSize, file.length - headerSize);
            return new Opened(new Key(secret, salt), data, old);
        } catch (AEADBadTagException e) {
            // GCM cannot tell these two apart, so the message covers both.
            throw new VaultException("Wrong password, or the file has been changed.", e);
        } catch (GeneralSecurityException e) {
            throw new VaultException("The vault could not be opened.", e);
        }
    }

    private static boolean startsWith(byte[] file, byte[] start) {
        return file.length >= start.length && Arrays.equals(start, Arrays.copyOf(file, start.length));
    }

    private static Cipher cipher(int mode, SecretKey key, byte[] nonce, byte[] header)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(header); // the header is not secret, but changes to it are detected too
        return cipher;
    }

    static SecretKey argon2(char[] password, byte[] salt, int memoryKb, int passes) {
        byte[] key = new byte[32];
        var generator = new Argon2BytesGenerator();
        generator.init(new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withMemoryAsKB(memoryKb).withIterations(passes).withParallelism(1).withSalt(salt).build());
        generator.generateBytes(password, key);
        return new SecretKeySpec(key, "AES");
    }

    /** Only used to open vaults made by version 1. */
    static SecretKey pbkdf2(char[] password, byte[] salt) throws GeneralSecurityException {
        var spec = new PBEKeySpec(password, salt, OLD_ROUNDS, 256);
        try {
            byte[] bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return new SecretKeySpec(bytes, "AES");
        } finally {
            spec.clearPassword();
        }
    }
}
