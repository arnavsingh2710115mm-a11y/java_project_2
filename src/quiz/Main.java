package quiz;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Entry point for the Review 1 Java Swing desktop application.
 */
public class Main {

    /**
     * Initializes the system look-and-feel, prepares database tables, and opens the login window.
     *
     * @param args command-line arguments (unused)
     */
    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            Database.initialize();
            SwingUtilities.invokeLater(() -> {
                try {
                    new LoginWindow().setVisible(true);
                } catch (Exception e) {
                    UI.error(null, e);
                }
            });
        } catch (Exception e) {
            UI.error(null, e);
        }
    }
}
