package minivault;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.LocalDate;

/** The form for adding or editing a login. */
class EntryDialog extends JDialog {
    /** Saves the entry, or explains why it could not. */
    interface Saver {
        void save(Entry entry) throws VaultException;
    }

    private final JTextField site = new JTextField(26);
    private final JTextField username = new JTextField(26);
    private final JPasswordField password = new JPasswordField(26);
    private final JTextField totp = new JTextField(26);
    private final JTextArea notes = new JTextArea(3, 26);
    private final JLabel strength = new JLabel(" ");
    private final JLabel message = new JLabel(" ");
    private final JPanel form = new JPanel(new GridBagLayout());
    private int row;

    EntryDialog(JFrame owner, Entry existing, Saver saver) {
        super(owner, existing == null ? "Add login" : "Edit login", true);
        if (existing != null) {
            site.setText(existing.site());
            username.setText(existing.username());
            password.setText(existing.password());
            totp.setText(existing.totp());
            notes.setText(existing.notes());
        }
        totp.putClientProperty("JTextField.placeholderText", "Optional: the setup key the website shows you");
        notes.setLineWrap(true);
        notes.setWrapStyleWord(true);
        password.getDocument().addDocumentListener(new TextListener(this::showStrength));
        showStrength();
        message.setForeground(new Color(0xA3182B));

        char dot = password.getEchoChar();
        var show = new JCheckBox("Show");
        show.addActionListener(e -> password.setEchoChar(show.isSelected() ? (char) 0 : dot));
        var generate = new JButton("Generate");
        generate.addActionListener(e -> password.setText(PasswordGenerator.generate(20)));
        var tools = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        tools.add(generate);
        tools.add(show);
        tools.add(strength);

        var save = new JButton("Save");
        save.addActionListener(e -> {
            try {
                String typed = new String(password.getPassword());
                boolean same = existing != null && existing.password().equals(typed);
                saver.save(new Entry(site.getText(), username.getText(), typed, notes.getText(), totp.getText(),
                        same ? existing.changed() : LocalDate.now()));
                dispose();
            } catch (VaultException | IllegalArgumentException problem) {
                message.setText(problem.getMessage());
            }
        });
        var cancel = new JButton("Cancel");
        cancel.addActionListener(e -> dispose());
        var buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.add(cancel);
        buttons.add(save);

        form.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
        addRow("Website", site);
        addRow("Username", username);
        addRow("Password", password);
        addRow("", tools);
        addRow("Two-factor key", totp);
        addRow("Notes", new JScrollPane(notes));
        addRow("", message);
        addRow("", buttons);
        setContentPane(form);
        getRootPane().setDefaultButton(save);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    private void showStrength() {
        String typed = new String(password.getPassword());
        strength.setText(typed.isEmpty() ? " " : HealthCheck.describe(HealthCheck.bits(typed)));
    }

    private void addRow(String label, JComponent field) {
        var left = new GridBagConstraints();
        left.gridy = row;
        left.anchor = GridBagConstraints.LINE_START;
        left.insets = new Insets(5, 0, 5, 14);
        form.add(new JLabel(label), left);
        var right = new GridBagConstraints();
        right.gridy = row++;
        right.gridx = 1;
        right.weightx = 1;
        right.fill = GridBagConstraints.HORIZONTAL;
        right.insets = new Insets(5, 0, 5, 0);
        form.add(field, right);
    }
}
