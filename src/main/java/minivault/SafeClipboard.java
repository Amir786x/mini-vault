package minivault;

import javax.swing.Timer;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;

/** Copies a password, then clears it again so it is not left lying around. */
class SafeClipboard {
    static final int SECONDS = 20;
    private String copied;
    private final Timer timer = new Timer(SECONDS * 1000, e -> clear());

    SafeClipboard() {
        timer.setRepeats(false);
    }

    void copy(String password) {
        clipboard().setContents(new StringSelection(password), null);
        copied = password;
        timer.restart();
    }

    /** Clears the clipboard, unless something else has been copied since. */
    void clear() {
        timer.stop();
        if (copied == null) {
            return;
        }
        try {
            if (clipboard().isDataFlavorAvailable(DataFlavor.stringFlavor)
                    && copied.equals(clipboard().getData(DataFlavor.stringFlavor))) {
                clipboard().setContents(new StringSelection(""), null);
            }
            copied = null;
        } catch (IllegalStateException e) {
            timer.restart(); // another app is using the clipboard, so try again later
        } catch (UnsupportedFlavorException | IOException e) {
            copied = null;
        }
    }

    private static Clipboard clipboard() {
        return Toolkit.getDefaultToolkit().getSystemClipboard();
    }
}
