package minivault;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.AWTEvent;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;

/** Switches between the locked and unlocked screens, and locks after a few quiet minutes. */
public class VaultWindow extends JFrame {
    private static final int LOCK_MINUTES = 3;
    private final Path file;
    private final SafeClipboard clipboard = new SafeClipboard();
    private final Timer idle = new Timer(LOCK_MINUTES * 60_000,
            e -> lock("Locked after " + LOCK_MINUTES + " minutes without use."));

    public VaultWindow(Path file) {
        super("mini-vault");
        this.file = file;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(760, 520);
        setLocationRelativeTo(null);
        idle.setRepeats(false);

        // Any mouse or keyboard use in this app starts the countdown again.
        Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
            if (idle.isRunning()) {
                idle.restart();
            }
        }, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                clipboard.clear();
            }

            @Override
            public void windowOpened(WindowEvent e) {
                if (getContentPane() instanceof LockPanel panel) {
                    panel.focus();
                }
            }
        });
        lock("");
    }

    void lock(String note) {
        idle.stop();
        clipboard.clear();
        for (Window dialog : getOwnedWindows()) {
            dialog.dispose(); // an open form could be showing a password
        }
        var panel = new LockPanel(file, note, this::unlocked);
        show(panel);
        getRootPane().setDefaultButton(panel.button());
        panel.focus();
    }

    void unlocked(Vault vault) {
        show(new VaultPanel(this, vault, clipboard, () -> lock("")));
        getRootPane().setDefaultButton(null);
        idle.restart();
    }

    private void show(JPanel panel) {
        setContentPane(panel);
        revalidate();
        repaint();
    }
}
