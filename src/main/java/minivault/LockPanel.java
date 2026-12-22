package minivault;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.SwingWorker;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** The first screen: make a new vault, or unlock the one you have. */
class LockPanel extends JPanel {
    private final Path file;
    private final Consumer<Vault> whenOpen;
    private final boolean isNew;
    private final JPasswordField password = new JPasswordField();
    private final JPasswordField repeat = new JPasswordField();
    private final JButton button;
    private final JLabel message = new JLabel(" ");

    LockPanel(Path file, String note, Consumer<Vault> whenOpen) {
        super(new GridBagLayout());
        this.file = file;
        this.whenOpen = whenOpen;
        isNew = !Files.exists(file);
        button = new JButton(isNew ? "Create vault" : "Unlock");

        var title = new JLabel(isNew ? "Create your vault" : "Unlock your vault");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        message.setForeground(new Color(0xA3182B));

        var form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        add(form, title, 6);
        add(form, new JLabel(!note.isEmpty() ? note : isNew
                ? "If you forget this password, nobody can recover it."
                : "Enter your master password."), 20);
        add(form, new JLabel("Master password"), 4);
        add(form, password, 12);
        if (isNew) {
            add(form, new JLabel("Type it again"), 4);
            add(form, repeat, 12);
        }
        add(form, button, 12);
        add(form, message, 0);
        add(form);

        button.addActionListener(e -> submit());
        password.addActionListener(e -> submit());
        repeat.addActionListener(e -> submit());
    }

    private static void add(JPanel form, Component part, int gap) {
        if (part instanceof JPasswordField field) {
            field.setPreferredSize(new Dimension(360, 34));
            field.setMaximumSize(new Dimension(360, 34));
        }
        ((javax.swing.JComponent) part).setAlignmentX(LEFT_ALIGNMENT);
        form.add(part);
        form.add(Box.createVerticalStrut(gap));
    }

    void focus() {
        password.requestFocusInWindow();
    }

    JButton button() {
        return button;
    }

    private void submit() {
        if (!button.isEnabled()) {
            return;
        }
        char[] typed = password.getPassword();
        if (isNew) {
            char[] again = repeat.getPassword();
            boolean same = Arrays.equals(typed, again);
            Arrays.fill(again, ' ');
            if (!same) {
                Arrays.fill(typed, ' ');
                message.setText("The two passwords do not match.");
                return;
            }
        }
        button.setEnabled(false);
        message.setText(" ");
        // Making the key is slow on purpose, so it runs in the background.
        new SwingWorker<Vault, Void>() {
            @Override
            protected Vault doInBackground() throws VaultException {
                try {
                    return isNew ? Vault.create(file, typed) : Vault.open(file, typed);
                } finally {
                    Arrays.fill(typed, ' ');
                }
            }

            @Override
            protected void done() {
                button.setEnabled(true);
                try {
                    Vault vault = get();
                    password.setText("");
                    repeat.setText("");
                    whenOpen.accept(vault);
                } catch (ExecutionException e) {
                    message.setText(e.getCause() instanceof VaultException problem
                            ? problem.getMessage() : "Something went wrong.");
                    password.selectAll();
                    focus();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }
}
