package minivault;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeaturesTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);
    @TempDir
    Path folder;

    static char[] password() {
        return "four random test words".toCharArray();
    }

    @Test
    void argon2GivesTheAnswerFromItsOfficialTests() {
        byte[] key = VaultCrypto.argon2("password".toCharArray(), "somesalt".getBytes(), 65536, 2).getEncoded();
        assertEquals("09316115d5cf24ed5a15a31a3ba326e5cf32edc24702987c02b6566f61913cf7", HexFormat.of().formatHex(key));
    }

    @Test
    void codesMatchTheOfficialExamples() {
        String secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"; // "12345678901234567890", from RFC 6238
        assertEquals("287082", Totp.code(secret, 59));
        assertEquals("081804", Totp.code(secret, 1111111109));
        assertEquals("005924", Totp.code(secret, 1234567890));
        assertEquals("279037", Totp.code(secret, 2000000000));
        assertEquals(1, Totp.secondsLeft(59));
        assertEquals(30, Totp.secondsLeft(60));
    }

    @Test
    void secretsAreTidiedAndMistakesAreRefused() {
        assertEquals("JBSWY3DPEHPK3PXP", Totp.clean(" jbsw y3dp-ehpk 3pxp "));
        assertEquals("JBSWY3DPEHPK3PXP", Totp.clean("otpauth://totp/Shop:sam?secret=JBSWY3DPEHPK3PXP&issuer=Shop&period=30"));
        assertEquals("", Totp.clean(""));
        for (String bad : List.of("hello", "JBSWY3DPEHPK3PX1", "otpauth://totp/x", "otpauth://totp/x?secret=JBSWY3DPEHPK3PXP&digits=8")) {
            assertThrows(IllegalArgumentException.class, () -> Totp.clean(bad), bad);
        }
    }

    @Test
    void everythingAboutALoginIsSaved() throws Exception {
        Path file = folder.resolve("a.vault");
        var entry = new Entry("shop.example", "sam", "Secret-123", "Line 1\nLine 2 \u00e9", "JBSWY3DPEHPK3PXP", TODAY);
        Vault.create(file, password()).add(entry);
        assertEquals(List.of(entry), Vault.open(file, password()).all());
    }

    @Test
    void oldVaultsOpenAndMoveToTheStrongerEncryption() throws Exception {
        var data = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(data)) {
            out.writeInt(1);
            out.writeUTF("mail.example");
            out.writeUTF("sam");
            out.writeUTF("Secret-One-123");
        }
        byte[] salt = new byte[16];
        byte[] nonce = new byte[12];
        byte[] header = ByteBuffer.allocate(37).put("MVLT1".getBytes()).putInt(600_000).put(salt).put(nonce).array();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, VaultCrypto.pbkdf2(password(), salt), new GCMParameterSpec(128, nonce));
        cipher.updateAAD(header);
        Path file = folder.resolve("old.vault");
        byte[] encrypted = cipher.doFinal(data.toByteArray());
        Files.write(file, ByteBuffer.allocate(37 + encrypted.length).put(header).put(encrypted).array());

        assertThrows(VaultException.class, () -> Vault.open(file, "not the password".toCharArray()));
        assertEquals("Secret-One-123", Vault.open(file, password()).all().get(0).password());
        assertTrue(Files.readString(file, StandardCharsets.ISO_8859_1).startsWith("MVLT2"));
        assertEquals(1, Vault.open(file, password()).all().size());
    }

    @Test
    void theMasterPasswordCanBeChanged() throws Exception {
        Path file = folder.resolve("a.vault");
        Vault vault = Vault.create(file, password());
        vault.add(new Entry("a.example", "", "x"));
        char[] changed = "another four words here".toCharArray();
        assertThrows(VaultException.class, () -> vault.changePassword("wrong wrong wrong".toCharArray(), changed.clone()));
        assertThrows(VaultException.class, () -> vault.changePassword(password(), "short".toCharArray()));
        vault.changePassword(password(), changed.clone());
        vault.add(new Entry("b.example", "", "x"));
        assertThrows(VaultException.class, () -> Vault.open(file, password()));
        assertEquals(2, Vault.open(file, changed).all().size());
    }

    @Test
    void twoWindowsCannotOverwriteEachOther() throws Exception {
        Path file = folder.resolve("a.vault");
        Vault first = Vault.create(file, password());
        Vault second = Vault.open(file, password());
        first.add(new Entry("a.example", "", "x"));
        assertThrows(VaultException.class, () -> second.add(new Entry("b.example", "", "x")));
        assertEquals(1, Vault.open(file, password()).all().size());
    }

    @Test
    void backupsAreKeptForAWeekOfUse() throws Exception {
        Path file = folder.resolve("a.vault");
        Vault.create(file, password());
        Files.createDirectories(Backups.folder(file));
        Files.writeString(Backups.folder(file).resolve("my own file.txt"), "keep me");
        for (int day = 0; day < 10; day++) {
            Backups.daily(file, TODAY.plusDays(day));
            Backups.daily(file, TODAY.plusDays(day));
        }
        try (var files = Files.list(Backups.folder(file))) {
            List<String> names = files.map(f -> f.getFileName().toString()).sorted().toList();
            assertEquals(8, names.size());
            assertEquals("2026-12-25 a.vault", names.get(0));
        }
        assertEquals(0, Vault.open(Backups.folder(file).resolve("2026-12-31 a.vault"), password()).all().size());
    }

    @Test
    void weakReusedOldAndLeakedPasswordsAreFound() {
        var weak = new Entry("weak", "", "Password123!");
        var twice = new Entry("one", "", "kV7#mQ2$xR9!");
        var again = new Entry("two", "", "kV7#mQ2$xR9!");
        var old = new Entry("old", "", "hT4&nB8*wL3?", "", "", TODAY.minusYears(4));
        var leaked = new Entry("leaked", "", "zD6%jF1@pS5+");
        var fine = new Entry("fine", "", PasswordGenerator.generate(20));
        assertEquals(Map.of(weak, "Weak", twice, "Used 2 times", again, "Used 2 times", old, "Over 3 years old", leaked, "Leaked"),
                HealthCheck.check(List.of(weak, twice, again, old, leaked, fine), Set.of("zD6%jF1@pS5+"), TODAY));
    }

    @Test
    void strengthIsNotFooledByLongButEasyPasswords() {
        for (String easy : List.of("", "a", "12345678901234567890", "aaaaaaaaaaaaaaaaaaaa", "qwertyuiop", "Liverpool2026!", "abcdefghijklmnop")) {
            assertEquals("Weak", HealthCheck.describe(HealthCheck.bits(easy)), easy);
        }
        assertEquals("Strong", HealthCheck.describe(HealthCheck.bits("correct horse battery staple")));
        for (int i = 0; i < 200; i++) {
            assertEquals("Strong", HealthCheck.describe(HealthCheck.bits(PasswordGenerator.generate(20))));
        }
    }

    @Test
    void leakChecksNeverSendThePassword() throws Exception {
        var sent = new ArrayList<String>();
        // SHA-1 of "password" is 5BAA61E4C9B93F3F0682250B6CF8331B7EE68FD8
        var checker = new LeakChecker(start -> {
            sent.add(start);
            return "0018A45C4D1DEF81644B54AB7F969B88D65:3\r\n1E4C9B93F3F0682250B6CF8331B7EE68FD8:52\r\n";
        });
        assertEquals(Set.of("password"), checker.check(List.of("password", "password", "something else")));
        assertEquals(2, sent.size());
        assertTrue(sent.contains("5BAA6") && sent.stream().allMatch(s -> s.length() == 5));
        assertTrue(new LeakChecker(start -> "1E4C9B93F3F0682250B6CF8331B7EE68FD8:0").check(List.of("password")).isEmpty());
    }

    @Test
    void browserExportsAreRead() throws Exception {
        Path file = folder.resolve("chrome.csv");
        Files.writeString(file, "\uFEFFname,url,username,password,note\r\nShop,https://www.shop.example/login?x=1,sam,\"a,\"\"b\"\"\",\"two\nlines\"\r\n"
                + "Empty,https://empty.example,sam,,\r\n\r\nApp,android://abc,sam,pw,");
        CsvImport.Result found = CsvImport.read(file);
        assertEquals(1, found.skipped());
        assertEquals(2, found.entries().size());
        Entry shop = found.entries().get(0);
        assertEquals("shop.example", shop.site());
        assertEquals("a,\"b\"", shop.password());
        assertEquals("two\nlines", shop.notes());

        Vault vault = Vault.create(folder.resolve("a.vault"), password());
        assertEquals(2, vault.addAll(found.entries()));
        assertEquals(0, vault.addAll(found.entries()));
        Files.writeString(file, "hello\nworld");
        assertThrows(VaultException.class, () -> CsvImport.read(file));
        Files.writeString(file, "");
        assertThrows(VaultException.class, () -> CsvImport.read(file));
    }

    @Test
    void aCopyOpensWithTheSamePassword() throws Exception {
        Vault vault = Vault.create(folder.resolve("a.vault"), password());
        vault.add(new Entry("a.example", "", "x"));
        vault.copyTo(folder.resolve("copy.vault"));
        assertEquals(vault.all(), Vault.open(folder.resolve("copy.vault"), password()).all());
        assertFalse(Files.readString(folder.resolve("copy.vault"), StandardCharsets.ISO_8859_1).contains("a.example"));
    }
}
