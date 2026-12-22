package minivault;

import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Runs the same thing however the text in a box changes. */
record TextListener(Runnable whenChanged) implements DocumentListener {
    @Override
    public void insertUpdate(DocumentEvent e) {
        whenChanged.run();
    }

    @Override
    public void removeUpdate(DocumentEvent e) {
        whenChanged.run();
    }

    @Override
    public void changedUpdate(DocumentEvent e) {
        whenChanged.run();
    }
}
