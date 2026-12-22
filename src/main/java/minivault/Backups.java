package minivault;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.List;

/** Keeps a copy of the vault for each of the last few days it was opened. The copies are encrypted too. */
final class Backups {
    static final int KEEP = 7;

    private Backups() {
    }

    static Path folder(Path vault) {
        return vault.toAbsolutePath().resolveSibling("backups");
    }

    /** Only called after the vault has opened properly, so a damaged file never replaces a good copy. */
    static void daily(Path vault, LocalDate today) throws IOException {
        Path folder = Files.createDirectories(folder(vault));
        String name = vault.getFileName().toString();
        Path copy = folder.resolve(today + " " + name);
        if (!Files.exists(copy)) {
            Files.copy(vault, copy, StandardCopyOption.COPY_ATTRIBUTES);
        }
        List<Path> copies;
        try (var files = Files.list(folder)) {
            copies = files.filter(file -> file.getFileName().toString().matches("\\d{4}-\\d\\d-\\d\\d .*")
                    && file.getFileName().toString().endsWith(" " + name)).sorted().toList();
        }
        for (Path old : copies.subList(0, Math.max(0, copies.size() - KEEP))) {
            Files.delete(old);
        }
    }
}
