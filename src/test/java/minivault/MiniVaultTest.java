package minivault;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MiniVaultTest {
    private static final Entry EMAIL = new Entry("mail.example", "sam", "Secret-One-123");
    private static final Entry SHOP = new Entry("Shop.example", "sam@mail.example", "Secret-Two-456");
    @TempDir
    Path folder;
    Path file;

    @BeforeEach
    void setUp() {
        file = folder.resolve("test.vault");
    }

    /** A made-up password, only for these tests. A new copy each time, as the app wipes them. */
    static char[] password() {
        return "four random test words".toCharArray();
    }

    @Test
    void savedLoginsLoadBack() throws Exception {
        Vault vault = Vault.create(file, password());
        vault.add(SHOP);
        vault.add(EMAIL);
        assertEquals(List.of(EMAIL, SHOP), Vault.open(file, password()).search(""));
    }

    @Test
    void wrongPasswordIsRefused() throws Exception {
        Vault.create(file, password());
        assertThrows(VaultException.class, () -> Vault.open(file, "not the password".toCharArray()));
    }

    @Test
    void nothingReadableIsInTheFile() throws Exception {
        Vault.create(file, password()).add(EMAIL);
        String raw = Files.readString(file, StandardCharsets.ISO_8859_1);
        assertFalse(raw.contains("mail.example") || raw.contains("sam") || raw.contains("Secret"));
    }

    @Test
    void anyChangeToTheFileIsDetected() throws Exception {
        Vault.create(file, password()).add(EMAIL);
        byte[] good = Files.readAllBytes(file);
        // One byte in each part: the name, rounds, salt, nonce, data and final tag.
        for (int position : new int[]{0, 7, 12, 28, 40, good.length - 1}) {
            byte[] bad = good.clone();
            bad[position] ^= 1;
            Files.write(file, bad);
            assertThrows(VaultException.class, () -> Vault.open(file, password()), "byte " + position);
        }
    }

    @Test
    void brokenFilesAreRefused() throws IOException {
        for (byte[] bad : new byte[][]{{}, "MVLT1".getBytes(), new byte[200]}) {
            Files.write(file, bad);
            assertThrows(VaultException.class, () -> Vault.open(file, password()));
        }
    }

    @Test
    void savingTwiceNeverGivesTheSameBytes() throws Exception {
        VaultCrypto.Key key = VaultCrypto.newKey(password());
        byte[] data = "same".getBytes();
        var results = new HashSet<String>();
        for (int i = 0; i < 100; i++) {
            results.add(new String(VaultCrypto.encrypt(data, key), StandardCharsets.ISO_8859_1));
        }
        assertEquals(100, results.size());
    }

    @Test
    void shortPasswordsAndExistingFilesAreRefused() throws Exception {
        assertThrows(VaultException.class, () -> Vault.create(file, "short".toCharArray()));
        assertFalse(Files.exists(file));
        Vault.create(file, password());
        assertThrows(VaultException.class, () -> Vault.create(file, password()));
    }

    @Test
    void searchEditAndRemove() throws Exception {
        Vault vault = Vault.create(file, password());
        vault.add(EMAIL);
        vault.add(SHOP);
        assertEquals(List.of(SHOP), vault.search("SHOP"));
        assertThrows(VaultException.class, () -> vault.add(new Entry("MAIL.example", "Sam", "x")));

        Entry changed = new Entry("mail.example", "sam", "New-Password-789");
        vault.replace(EMAIL, changed);
        vault.remove(SHOP);
        assertEquals(List.of(changed), Vault.open(file, password()).search(""));
    }

    @Test
    void entriesAreCheckedAndNeverPrintThePassword() {
        assertThrows(IllegalArgumentException.class, () -> new Entry(" ", "sam", "x"));
        assertThrows(IllegalArgumentException.class, () -> new Entry("a.example", "sam", ""));
        assertFalse(EMAIL.toString().contains("Secret"));
    }

    @Test
    void generatedPasswordsUseEveryKindOfCharacter() {
        var seen = new HashSet<String>();
        for (int i = 0; i < 500; i++) {
            String made = PasswordGenerator.generate(20);
            assertEquals(20, made.length());
            assertTrue(made.matches(".*[A-Z].*") && made.matches(".*[a-z].*")
                    && made.matches(".*[0-9].*") && made.matches(".*[^A-Za-z0-9].*"), made);
            seen.add(made);
        }
        assertEquals(500, seen.size());
    }
}
