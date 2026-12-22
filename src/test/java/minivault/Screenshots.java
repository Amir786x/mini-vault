package minivault;

import com.formdev.flatlaf.FlatLightLaf;

import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

/** Run this to make the picture in the README again. Everything in it is made up. */
public class Screenshots {
    public static void main(String[] args) throws Exception {
        Path file = Files.createTempDirectory("mini-vault").resolve("demo.vault");
        Vault vault = Vault.create(file, "four random demo words".toCharArray());
        LocalDate today = LocalDate.now();
        String user = "student@mail.example";
        vault.add(new Entry("bank.example", user, PasswordGenerator.generate(20), "", "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", today));
        vault.add(new Entry("games.example", user, "Dragon2024!"));
        vault.add(new Entry("mail.example", user, PasswordGenerator.generate(20), "", "JBSWY3DPEHPK3PXP", today));
        String reused = PasswordGenerator.generate(16);
        vault.add(new Entry("music.example", user, reused));
        vault.add(new Entry("shop.example", user, reused));
        vault.add(new Entry("university.example", user, PasswordGenerator.generate(20), "", "", today.minusYears(4)));
        FlatLightLaf.setup();
        var window = new VaultWindow[1];
        SwingUtilities.invokeAndWait(() -> {
            window[0] = new VaultWindow(file);
            window[0].setSize(860, 460);
            window[0].setVisible(true);
            window[0].unlocked(vault);
            ((VaultPanel) window[0].getContentPane()).select(0);
        });
        Thread.sleep(1000);
        save(window[0], "vault");
        System.exit(0);
    }

    private static void save(JFrame window, String name) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var content = window.getContentPane();
            var picture = new BufferedImage(content.getWidth() * 2, content.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
            var brush = picture.createGraphics();
            brush.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            brush.scale(2, 2);
            content.paint(brush);
            brush.dispose();
            try {
                new File("docs").mkdirs();
                ImageIO.write(picture, "png", new File("docs/" + name + ".png"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        System.out.println("Saved docs/" + name + ".png");
    }
}
