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
import javax.swing.JTextField;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

/** The form for adding or editing a login. */
class EntryDialog extends JDialog {
    /** Saves the entry, or explains why it could not. */
    interface Saver {
        void save(Entry entry) throws VaultException;
    }

    private final JTextField site = new JTextField(26);
    private final JTextField username = new JTextField(26);
    private final JPasswordField password = new JPasswordField(26);
    private final JLabel message = new JLabel(" ");
    private final JPanel form = new JPanel(new GridBagLayout());
    private int row;

    EntryDialog(JFrame owner, Entry existing, Saver saver) {
        super(owner, existing == null ? "Add login" : "Edit login", true);
        if (existing != null) {
            site.setText(existing.site());
            username.setText(existing.username());
            password.setText(existing.password());
        }
        message.setForeground(new Color(0xA3182B));

        char dot = password.getEchoChar();
        var show = new JCheckBox("Show");
        show.addActionListener(e -> password.setEchoChar(show.isSelected() ? (char) 0 : dot));
        var generate = new JButton("Generate");
        generate.addActionListener(e -> password.setText(PasswordGenerator.generate(20)));
        var tools = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        tools.add(generate);
        tools.add(show);

        var save = new JButton("Save");
        save.addActionListener(e -> {
            try {
                saver.save(new Entry(site.getText(), username.getText(), new String(password.getPassword())));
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
        addRow("", message);
        addRow("", buttons);
        setContentPane(form);
        getRootPane().setDefaultButton(save);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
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
