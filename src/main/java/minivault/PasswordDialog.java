package minivault;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.SwingWorker;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.Arrays;
import java.util.concurrent.ExecutionException;

/** The form for changing the master password. */
class PasswordDialog extends JDialog {
    private final JPasswordField current = new JPasswordField(26);
    private final JPasswordField changed = new JPasswordField(26);
    private final JPasswordField repeat = new JPasswordField(26);
    private final JLabel message = new JLabel(" ");
    private final JButton save = new JButton("Change password");

    PasswordDialog(JFrame owner, Vault vault, Runnable whenDone) {
        super(owner, "Change master password", true);
        message.setForeground(new Color(0xA3182B));
        save.addActionListener(e -> submit(vault, whenDone));
        var cancel = new JButton("Cancel");
        cancel.addActionListener(e -> dispose());
        var buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.add(cancel);
        buttons.add(save);

        var form = new JPanel(new GridLayout(0, 1, 0, 6));
        form.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
        form.add(new JLabel("Current master password"));
        form.add(current);
        form.add(new JLabel("New master password"));
        form.add(changed);
        form.add(new JLabel("Type the new one again"));
        form.add(repeat);
        form.add(message);
        form.add(new JLabel("Older backups still open with the old password."));
        form.add(buttons);
        setContentPane(form);
        getRootPane().setDefaultButton(save);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    private void submit(Vault vault, Runnable whenDone) {
        char[] old = current.getPassword();
        char[] typed = changed.getPassword();
        char[] again = repeat.getPassword();
        boolean same = Arrays.equals(typed, again);
        Arrays.fill(again, ' ');
        if (!same) {
            Arrays.fill(old, ' ');
            Arrays.fill(typed, ' ');
            message.setText("The two new passwords do not match.");
            return;
        }
        save.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws VaultException {
                try {
                    vault.changePassword(old, typed);
                } finally {
                    Arrays.fill(old, ' ');
                    Arrays.fill(typed, ' ');
                }
                return null;
            }

            @Override
            protected void done() {
                save.setEnabled(true);
                try {
                    get();
                    dispose();
                    whenDone.run();
                } catch (ExecutionException e) {
                    message.setText(e.getCause() instanceof VaultException problem
                            ? problem.getMessage() : "Something went wrong.");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }
}
