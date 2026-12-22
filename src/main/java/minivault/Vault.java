package minivault;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/** An unlocked vault. Every change is saved to the encrypted file straight away. */
public class Vault {
    public static final int SHORTEST_PASSWORD = 12;
    private static final Comparator<Entry> ORDER = Comparator
            .comparing(Entry::site, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Entry::username, String.CASE_INSENSITIVE_ORDER);

    private final Path file;
    private VaultCrypto.Key key;
    private byte[] lastSaved; // the start of the file as we left it, to notice if another copy of the app changes it
    private List<Entry> entries;

    private Vault(Path file, VaultCrypto.Key key, List<Entry> entries) {
        this.file = file;
        this.key = key;
        this.entries = entries;
    }

    public static Vault create(Path file, char[] password) throws VaultException {
        checkLength(password);
        if (Files.exists(file)) {
            throw new VaultException("A vault already exists there.");
        }
        var vault = new Vault(file, VaultCrypto.newKey(password), List.of());
        vault.save(List.of());
        return vault;
    }

    public static Vault open(Path file, char[] password) throws VaultException {
        try {
            VaultCrypto.Opened opened = VaultCrypto.decrypt(Files.readAllBytes(file), password);
            try {
                var vault = new Vault(file, opened.key(), fromBytes(opened.data(), opened.old()));
                vault.lastSaved = start(file);
                Backups.daily(file, LocalDate.now());
                if (opened.old()) { // made by version 1, so move it to the stronger encryption
                    vault.key = VaultCrypto.newKey(password);
                    vault.save(vault.entries);
                }
                return vault;
            } finally {
                Arrays.fill(opened.data(), (byte) 0);
            }
        } catch (IOException e) {
            throw new VaultException("The vault file could not be read.", e);
        }
    }

    private static void checkLength(char[] password) throws VaultException {
        if (password.length < SHORTEST_PASSWORD) {
            throw new VaultException("Use at least " + SHORTEST_PASSWORD
                    + " characters. A few random words works well.");
        }
    }

    /** The current password is asked for again, in case someone finds the vault left open. */
    public void changePassword(char[] current, char[] changed) throws VaultException {
        checkLength(changed);
        try {
            VaultCrypto.Opened opened = VaultCrypto.decrypt(Files.readAllBytes(file), current);
            Arrays.fill(opened.data(), (byte) 0);
        } catch (IOException e) {
            throw new VaultException("The vault file could not be read.", e);
        }
        VaultCrypto.Key old = key;
        key = VaultCrypto.newKey(changed);
        try {
            save(entries);
        } catch (VaultException e) {
            key = old;
            throw e;
        }
    }

    /** Saves an encrypted copy, which opens with the same master password. */
    public void copyTo(Path target) throws VaultException {
        try {
            Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new VaultException("The backup could not be saved there.", e);
        }
    }

    public List<Entry> all() {
        return entries;
    }

    public List<Entry> search(String text) {
        String wanted = text.strip().toLowerCase(Locale.ROOT);
        return entries.stream()
                .filter(e -> e.site().toLowerCase(Locale.ROOT).contains(wanted)
                        || e.username().toLowerCase(Locale.ROOT).contains(wanted))
                .toList();
    }

    public void add(Entry entry) throws VaultException {
        var updated = new ArrayList<>(entries);
        addTo(updated, entry);
        save(updated);
    }

    /** Adds every login that is not already here, and returns how many were added. */
    public int addAll(List<Entry> more) throws VaultException {
        var updated = new ArrayList<>(entries);
        var seen = new TreeSet<>(ORDER);
        seen.addAll(entries);
        more.stream().filter(seen::add).forEach(updated::add);
        int added = updated.size() - entries.size();
        updated.sort(ORDER);
        save(updated);
        return added;
    }

    public void replace(Entry old, Entry entry) throws VaultException {
        var updated = new ArrayList<>(entries);
        updated.remove(old);
        addTo(updated, entry);
        save(updated);
    }

    public void remove(Entry entry) throws VaultException {
        var updated = new ArrayList<>(entries);
        updated.remove(entry);
        save(updated);
    }

    private static void addTo(List<Entry> list, Entry entry) throws VaultException {
        if (list.stream().anyMatch(e -> ORDER.compare(e, entry) == 0)) {
            throw new VaultException("You already have that username saved for that website.");
        }
        list.add(entry);
        list.sort(ORDER);
    }

    /** The list in memory only changes once the file has been saved, so they always match. */
    private void save(List<Entry> updated) throws VaultException {
        byte[] data = null;
        try {
            if (lastSaved != null && !Arrays.equals(lastSaved, start(file))) {
                throw new VaultException("The vault was changed by another window. Lock it and open it again.");
            }
            data = toBytes(updated);
            byte[] encrypted = VaultCrypto.encrypt(data, key);
            Path folder = file.toAbsolutePath().getParent();
            Files.createDirectories(folder);
            // Write a new file, then swap it in, so a crash cannot destroy the old vault.
            Path temporary = Files.createTempFile(folder, "saving", ".vault");
            try {
                Files.write(temporary, encrypted);
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
            entries = List.copyOf(updated);
            lastSaved = Arrays.copyOf(encrypted, VaultCrypto.HEADER_SIZE);
        } catch (IOException e) {
            throw new VaultException("The vault could not be saved. Nothing was changed.", e);
        } finally {
            if (data != null) {
                Arrays.fill(data, (byte) 0);
            }
        }
    }

    /** The start holds the nonce, which is different after every save. */
    private static byte[] start(Path file) throws IOException {
        try (var input = Files.newInputStream(file)) {
            return input.readNBytes(VaultCrypto.HEADER_SIZE);
        }
    }

    private static byte[] toBytes(List<Entry> entries) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeInt(entries.size());
            for (Entry entry : entries) {
                out.writeUTF(entry.site());
                out.writeUTF(entry.username());
                out.writeUTF(entry.password());
                out.writeUTF(entry.notes());
                out.writeUTF(entry.totp());
                out.writeLong(entry.changed().toEpochDay());
            }
        }
        return bytes.toByteArray();
    }

    private static List<Entry> fromBytes(byte[] data, boolean old) throws IOException {
        try (var in = new DataInputStream(new ByteArrayInputStream(data))) {
            var entries = new ArrayList<Entry>();
            for (int left = in.readInt(); left > 0; left--) {
                var basic = new Entry(in.readUTF(), in.readUTF(), in.readUTF());
                entries.add(old ? basic : new Entry(basic.site(), basic.username(), basic.password(),
                        in.readUTF(), in.readUTF(), LocalDate.ofEpochDay(in.readLong())));
            }
            return List.copyOf(entries);
        }
    }
}
