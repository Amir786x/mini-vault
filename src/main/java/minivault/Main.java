package minivault;

import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.SwingUtilities;
import java.nio.file.Path;

public class Main {
    public static void main(String[] args) {
        Path file = args.length > 0 ? Path.of(args[0])
                : Path.of(System.getProperty("user.home"), "mini-vault", "my.vault");
        FlatLightLaf.setup();
        SwingUtilities.invokeLater(() -> new VaultWindow(file).setVisible(true));
    }
}
