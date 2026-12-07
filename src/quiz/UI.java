package quiz;

import java.awt.Component;
import java.awt.GridLayout;
import java.awt.Insets;
import java.sql.SQLException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/**
 * Shared Swing helper utilities for buttons, dialogs, forms, tables, and user-friendly error alerts.
 */
public class UI {

    /**
     * Functional interface allowing Swing button callbacks to throw checked exceptions.
     */
    public interface Action {

        /**
         * Executes the button callback.
         *
         * @throws Exception if validation or database work fails
         */
        void run() throws Exception;
    }

    /**
     * Creates a {@link JButton} wired to an {@link Action} that displays checked and runtime errors cleanly.
     *
     * @param text button label
     * @param action callback to run when clicked
     * @return configured button
     */
    public static JButton button(String text, Action action) {
        JButton button = new JButton(text);
        button.addActionListener(event -> {
            try {
                action.run();
            } catch (QuizNotFoundException e) {
                JOptionPane.showMessageDialog(
                    button, e.getMessage(), "Quiz not found", JOptionPane.WARNING_MESSAGE
                );
            } catch (Exception e) {
                error(button, e);
            }
        });
        return button;
    }

    /**
     * Displays a readable error dialog, translating common SQL constraint codes into plain guidance.
     *
     * @param parent parent Swing component (may be {@code null})
     * @param error thrown exception
     */
    public static void error(Component parent, Exception error) {
        error.printStackTrace();
        String message = error.getMessage();
        if (error instanceof SQLException sqlException) {
            String state = sqlException.getSQLState();
            if ("23505".equals(state)) {
                message = "This email is already registered.";
            } else if ("23503".equals(state)) {
                message = "This item has linked quizzes or results. Keep it to preserve those records.";
            } else {
                message = "The database operation failed. Your change was not saved.\n"
                    + "Close any second copy of the app and try again.\nDetails are in the terminal.";
            }
        }
        JOptionPane.showMessageDialog(parent, message, "Please check", JOptionPane.ERROR_MESSAGE);
    }

    /**
     * Creates a two-column padded form panel.
     *
     * @return configured {@link JPanel}
     */
    public static JPanel form() {
        JPanel panel = new JPanel(new GridLayout(0, 2, 12, 12));
        panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        return panel;
    }

    /**
     * Adds a label and input component pair to a form panel.
     *
     * @param panel target form panel
     * @param label field label text
     * @param component input component
     */
    public static void field(JPanel panel, String label, Component component) {
        panel.add(new JLabel(label));
        panel.add(component);
    }

    /**
     * Displays a Yes/No confirmation prompt.
     *
     * @param parent parent component
     * @param message confirmation question
     * @return {@code true} if the user clicked Yes
     */
    public static boolean confirm(Component parent, String message) {
        int result = JOptionPane.showConfirmDialog(parent, message, "Confirm", JOptionPane.YES_NO_OPTION);
        return result == JOptionPane.YES_OPTION;
    }

    /**
     * Creates a read-only {@link DefaultTableModel} with the specified column headers.
     *
     * @param columns column header titles
     * @return read-only table model
     */
    public static DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    /**
     * Creates a single-selection sortable {@link JTable} backed by the given model.
     *
     * @param model table data model
     * @return configured {@link JTable}
     */
    public static JTable table(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setRowHeight(30);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.getTableHeader().setReorderingAllowed(false);
        return table;
    }

    /**
     * Returns the model row index of the currently selected row, or throws if no row is selected.
     *
     * @param table Swing table to inspect
     * @return zero-based model row index
     */
    public static int selected(JTable table) {
        if (table.getSelectedRow() < 0) {
            throw new IllegalArgumentException("Select a row first.");
        }
        return table.convertRowIndexToModel(table.getSelectedRow());
    }

    /**
     * Displays scrollable read-only text in a modal dialog window.
     *
     * @param parent parent component
     * @param title dialog window title
     * @param content text body to display
     */
    public static void text(Component parent, String title, String content) {
        JTextArea area = new JTextArea(content, 25, 75);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setCaretPosition(0);
        area.setMargin(new Insets(12, 12, 12, 12));
        JOptionPane.showMessageDialog(parent, new JScrollPane(area), title, JOptionPane.PLAIN_MESSAGE);
    }
}
