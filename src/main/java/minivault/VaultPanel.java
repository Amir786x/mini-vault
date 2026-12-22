package minivault;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;

/** The main screen, shown while the vault is unlocked. */
class VaultPanel extends JPanel {
    private final JFrame owner;
    private final Vault vault;
    private final SafeClipboard clipboard;
    private final EntryTable model = new EntryTable();
    private final JTable table = new JTable(model);
    private final JTextField search = new JTextField();
    private final JLabel status = new JLabel(" ");
    private final JButton copy = new JButton("Copy password");
    private final JButton edit = new JButton("Edit...");
    private final JButton delete = new JButton("Delete...");

    VaultPanel(JFrame owner, Vault vault, SafeClipboard clipboard, Runnable lock) {
        super(new BorderLayout(0, 14));
        this.owner = owner;
        this.vault = vault;
        this.clipboard = clipboard;
        setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        search.putClientProperty("JTextField.placeholderText", "Search websites and usernames");
        var add = new JButton("Add login...");
        var lockButton = new JButton("Lock");
        var topButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        topButtons.add(add);
        topButtons.add(lockButton);
        var top = new JPanel(new BorderLayout(8, 0));
        top.add(search, BorderLayout.CENTER);
        top.add(topButtons, BorderLayout.EAST);

        var renderer = new DefaultTableCellRenderer();
        renderer.putClientProperty("html.disable", true); // text starting <html> stays as text
        table.setDefaultRenderer(Object.class, renderer);
        table.setRowHeight(30);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);

        var actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.add(delete);
        actions.add(edit);
        actions.add(copy);
        var bottom = new JPanel(new BorderLayout());
        bottom.add(status, BorderLayout.CENTER);
        bottom.add(actions, BorderLayout.EAST);

        add(top, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        add.addActionListener(e -> {
            new EntryDialog(owner, null, vault::add).setVisible(true);
            refresh();
        });
        lockButton.addActionListener(e -> lock.run());
        copy.addActionListener(e -> copySelected());
        edit.addActionListener(e -> editSelected());
        delete.addActionListener(e -> deleteSelected());
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && selected() != null) {
                    copySelected();
                }
            }
        });
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                refresh();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                refresh();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                refresh();
            }
        });
        refresh();
    }

    private Entry selected() {
        int row = table.getSelectedRow();
        return row < 0 ? null : model.entries.get(row);
    }

    private void copySelected() {
        try {
            clipboard.copy(selected().password());
            status.setText("Copied. It will be cleared in " + SafeClipboard.SECONDS + " seconds.");
        } catch (IllegalStateException e) {
            status.setText("Another app is using the clipboard. Try again.");
        }
    }

    private void editSelected() {
        Entry old = selected();
        new EntryDialog(owner, old, changed -> vault.replace(old, changed)).setVisible(true);
        refresh();
    }

    private void deleteSelected() {
        Entry entry = selected();
        var question = new JLabel();
        question.putClientProperty("html.disable", true);
        question.setText("Delete the login for " + entry.site() + "? This cannot be undone.");
        if (JOptionPane.showConfirmDialog(owner, question, "Delete login",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                vault.remove(entry);
                refresh();
            } catch (VaultException e) {
                status.setText(e.getMessage());
            }
        }
    }

    private void refresh() {
        model.entries = vault.search(search.getText());
        model.fireTableDataChanged();
        int count = model.entries.size();
        status.setText(count == 0 && search.getText().isBlank() ? "No logins yet. Add your first one."
                : count == 1 ? "1 login" : count + " logins");
        updateButtons();
    }

    private void updateButtons() {
        boolean any = selected() != null;
        copy.setEnabled(any);
        edit.setEnabled(any);
        delete.setEnabled(any);
    }

    /** Passwords are never put in the table, so they cannot be seen or copied from it. */
    private static class EntryTable extends AbstractTableModel {
        private static final String[] COLUMNS = {"Website", "Username", "Password"};
        private List<Entry> entries = List.of();

        @Override
        public int getRowCount() {
            return entries.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Object getValueAt(int row, int column) {
            return switch (column) {
                case 0 -> entries.get(row).site();
                case 1 -> entries.get(row).username();
                default -> "\u2022".repeat(10);
            };
        }
    }
}
