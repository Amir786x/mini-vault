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

/** Run this to make the picture in the README again. Everything in it is made up. */
public class Screenshots {
    public static void main(String[] args) throws Exception {
        Path file = Files.createTempDirectory("mini-vault").resolve("demo.vault");
        Vault vault = Vault.create(file, "four random demo words".toCharArray());
        for (String site : new String[]{"bank.example", "mail.example", "music.example", "shop.example", "university.example"}) {
            vault.add(new Entry(site, "student@mail.example", PasswordGenerator.generate(20)));
        }
        FlatLightLaf.setup();
        var window = new VaultWindow[1];
        SwingUtilities.invokeAndWait(() -> {
            window[0] = new VaultWindow(file);
            window[0].setSize(760, 400);
            window[0].setVisible(true);
            window[0].unlocked(vault);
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
