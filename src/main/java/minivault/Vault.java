package minivault;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** An unlocked vault. Every change is saved to the encrypted file straight away. */
public class Vault {
    public static final int SHORTEST_PASSWORD = 12;
    private static final Comparator<Entry> ORDER = Comparator
            .comparing(Entry::site, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Entry::username, String.CASE_INSENSITIVE_ORDER);

    private final Path file;
    private final VaultCrypto.Key key;
    private List<Entry> entries;

    private Vault(Path file, VaultCrypto.Key key, List<Entry> entries) {
        this.file = file;
        this.key = key;
        this.entries = entries;
    }

    public static Vault create(Path file, char[] password) throws VaultException {
        if (password.length < SHORTEST_PASSWORD) {
            throw new VaultException("Use at least " + SHORTEST_PASSWORD
                    + " characters. A few random words works well.");
        }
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
                return new Vault(file, opened.key(), fromBytes(opened.data()));
            } finally {
                Arrays.fill(opened.data(), (byte) 0);
            }
        } catch (IOException e) {
            throw new VaultException("The vault file could not be read.", e);
        }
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
        } catch (IOException e) {
            throw new VaultException("The vault could not be saved. Nothing was changed.", e);
        } finally {
            if (data != null) {
                Arrays.fill(data, (byte) 0);
            }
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
            }
        }
        return bytes.toByteArray();
    }

    private static List<Entry> fromBytes(byte[] data) throws IOException {
        try (var in = new DataInputStream(new ByteArrayInputStream(data))) {
            var entries = new ArrayList<Entry>();
            for (int left = in.readInt(); left > 0; left--) {
                entries.add(new Entry(in.readUTF(), in.readUTF(), in.readUTF()));
            }
            return List.copyOf(entries);
        }
    }
}
