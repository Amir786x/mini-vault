package minivault;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;

/** The main screen, shown while the vault is unlocked. */
class VaultPanel extends JPanel {
    private final JFrame owner;
    private final Vault vault;
    private final SafeClipboard clipboard;
    private final EntryTable model = new EntryTable();
    private final JTable table = new JTable(model);
    private final JTextField search = new JTextField();
    private final JLabel status = new JLabel(" ");
    private final JLabel code = new JLabel(" ");
    private final Timer clock = new Timer(1000, e -> showCode());
    private final JCheckBox onlyProblems = new JCheckBox("Needs attention");
    private final Set<String> leaked = new HashSet<>();
    private final JButton copy = new JButton("Copy password");
    private final JButton copyUser = new JButton("Copy username");
    private final JButton copyCode = new JButton("Copy code");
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
        var more = new JButton("More");
        var lockButton = new JButton("Lock");
        var topButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        topButtons.add(onlyProblems);
        topButtons.add(add);
        topButtons.add(more);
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
        actions.add(copyUser);
        actions.add(copyCode);
        actions.add(copy);
        var bottom = new JPanel(new BorderLayout());
        code.setFont(code.getFont().deriveFont(Font.BOLD, 18f));
        var left = new JPanel(new GridLayout(2, 1));
        left.add(code);
        left.add(status);
        bottom.add(left, BorderLayout.CENTER);
        bottom.add(actions, BorderLayout.SOUTH);

        add(top, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        add.addActionListener(e -> {
            new EntryDialog(owner, null, vault::add).setVisible(true);
            refresh();
        });
        lockButton.addActionListener(e -> lock.run());
        copy.addActionListener(e -> copySelected());
        copyUser.addActionListener(e -> copy(selected().username()));
        copyCode.addActionListener(e -> copy(Totp.code(selected().totp(), now())));
        onlyProblems.addActionListener(e -> refresh());
        JPopupMenu menu = menu();
        more.addActionListener(e -> menu.show(more, 0, more.getHeight()));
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
        search.getDocument().addDocumentListener(new TextListener(this::refresh));
        refresh();
    }

    /** Used by the screenshot tool. */
    void select(int row) {
        table.setRowSelectionInterval(row, row);
    }

    @Override
    public void removeNotify() {
        clock.stop(); // the vault was locked, so this screen is finished with
        super.removeNotify();
    }

    private JPopupMenu menu() {
        var menu = new JPopupMenu();
        addTo(menu, "Check for leaked passwords...", this::checkLeaks);
        addTo(menu, "Import from a browser...", this::importFile);
        addTo(menu, "Save a backup...", this::saveBackup);
        addTo(menu, "Change master password...", () -> new PasswordDialog(owner, vault,
                () -> status.setText("Master password changed.")).setVisible(true));
        return menu;
    }

    private static void addTo(JPopupMenu menu, String name, Runnable action) {
        var item = new JMenuItem(name);
        item.addActionListener(e -> action.run());
        menu.add(item);
    }

    private void checkLeaks() {
        if (JOptionPane.showConfirmDialog(owner, """
                This asks Have I Been Pwned whether any of your passwords are in a known data breach.
                Your passwords are not sent. Only a small part of a fingerprint of each one is.""",
                "Check for leaked passwords", JOptionPane.OK_CANCEL_OPTION, JOptionPane.INFORMATION_MESSAGE)
                != JOptionPane.OK_OPTION) {
            return;
        }
        List<String> passwords = vault.all().stream().map(Entry::password).toList();
        status.setText("Checking...");
        new SwingWorker<Set<String>, Void>() {
            @Override
            protected Set<String> doInBackground() throws Exception {
                return LeakChecker.online().check(passwords);
            }

            @Override
            protected void done() {
                try {
                    leaked.clear();
                    leaked.addAll(get());
                    refresh();
                    long logins = vault.all().stream().filter(entry -> leaked.contains(entry.password())).count();
                    status.setText(logins == 0 ? "None of your passwords are in a known breach."
                            : logins + (logins == 1 ? " login uses" : " logins use") + " a leaked password. Change it now.");
                } catch (ExecutionException e) {
                    status.setText("The check did not work. Are you online?");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    private void importFile() {
        var chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("Password exports (.csv)", "csv"));
        if (chooser.showOpenDialog(owner) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            CsvImport.Result found = CsvImport.read(chooser.getSelectedFile().toPath());
            int added = vault.addAll(found.entries());
            refresh();
            int left = found.entries().size() - added + found.skipped();
            JOptionPane.showMessageDialog(owner, added + " logins added" + (left == 0 ? "." : ", and " + left
                    + " left out because they were already here or incomplete.")
                    + "\nNow delete the file you imported, because anyone can read the passwords in it.",
                    "Import finished", JOptionPane.WARNING_MESSAGE);
        } catch (VaultException e) {
            status.setText(e.getMessage());
        } catch (IOException e) {
            status.setText("That file could not be read.");
        }
    }

    private void saveBackup() {
        var chooser = new JFileChooser();
        chooser.setSelectedFile(new File("mini-vault-backup-" + LocalDate.now() + ".vault"));
        if (chooser.showSaveDialog(owner) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File target = chooser.getSelectedFile();
        if (target.exists() && JOptionPane.showConfirmDialog(owner, "Replace the file that is already there?",
                "Save a backup", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }
        try {
            vault.copyTo(target.toPath());
            status.setText("Backup saved. It opens with your master password.");
        } catch (VaultException e) {
            status.setText(e.getMessage());
        }
    }

    private static long now() {
        return System.currentTimeMillis() / 1000;
    }

    private void showCode() {
        Entry entry = selected();
        if (entry == null || !entry.hasTotp()) {
            code.setText(" ");
            clock.stop();
            return;
        }
        String digits = Totp.code(entry.totp(), now());
        code.setText(digits.substring(0, 3) + " " + digits.substring(3) + "   " + Totp.secondsLeft(now()) + "s");
        clock.start();
    }

    private Entry selected() {
        int row = table.getSelectedRow();
        return row < 0 ? null : model.entries.get(row);
    }

    private void copySelected() {
        copy(selected().password());
    }

    private void copy(String text) {
        try {
            clipboard.copy(text);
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
        model.problems = HealthCheck.check(vault.all(), leaked, LocalDate.now());
        model.entries = vault.search(search.getText()).stream()
                .filter(entry -> !onlyProblems.isSelected() || model.problems.containsKey(entry)).toList();
        model.fireTableDataChanged();
        int count = model.entries.size();
        int problems = model.problems.size();
        status.setText(vault.all().isEmpty() ? "No logins yet. Add your first one."
                : (count == 1 ? "1 login" : count + " logins")
                + (problems == 0 ? "" : ". " + problems + (problems == 1 ? " needs" : " need") + " attention."));
        updateButtons();
    }

    private void updateButtons() {
        boolean any = selected() != null;
        copy.setEnabled(any);
        edit.setEnabled(any);
        delete.setEnabled(any);
        copyUser.setEnabled(any && !selected().username().isEmpty());
        copyCode.setEnabled(any && selected().hasTotp());
        showCode();
    }

    /** Passwords are never put in the table, so they cannot be seen or copied from it. */
    private static class EntryTable extends AbstractTableModel {
        private static final String[] COLUMNS = {"Website", "Username", "Password", "Two-factor", "Password health"};
        private List<Entry> entries = List.of();
        private Map<Entry, String> problems = Map.of();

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
                case 2 -> "\u2022".repeat(10);
                case 3 -> entries.get(row).hasTotp() ? "On" : "";
                default -> problems.getOrDefault(entries.get(row), "Good");
            };
        }
    }
}
