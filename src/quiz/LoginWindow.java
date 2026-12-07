package quiz;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * Swing login, self-registration, and first-administrator setup window for the desktop app.
 */
public class LoginWindow extends JFrame {

    private final UserDAO users = new UserDAO();
    private final JTextField email = new JTextField(24);
    private final JPasswordField password = new JPasswordField(24);

    /**
     * Builds the login window and prompts for first-admin creation if the database has no users.
     *
     * @throws Exception if checking database setup status fails
     */
    public LoginWindow() throws Exception {
        super("Java Quiz Platform");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        JPanel body = new JPanel(new BorderLayout(12, 12));
        body.setBorder(BorderFactory.createEmptyBorder(28, 28, 28, 28));

        JLabel heading = new JLabel("Java Quiz Platform");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 26f));
        body.add(heading, BorderLayout.NORTH);

        JPanel fields = UI.form();
        UI.field(fields, "Email", email);
        UI.field(fields, "Password", password);
        body.add(fields, BorderLayout.CENTER);

        JPanel actions = new JPanel();
        JButton loginButton = UI.button("Log in", () -> {
            User user = users.login(email.getText(), new String(password.getPassword()));
            new Dashboard(user).setVisible(true);
            dispose();
        });
        actions.add(loginButton);
        actions.add(UI.button("Create account", () -> accountForm(false)));
        body.add(actions, BorderLayout.SOUTH);

        setContentPane(body);
        getRootPane().setDefaultButton(loginButton);
        pack();
        setMinimumSize(new Dimension(550, 260));
        setLocationRelativeTo(null);

        if (users.needsSetup()) {
            SwingUtilities.invokeLater(() -> {
                JOptionPane.showMessageDialog(
                    this, "Welcome. Create the first administrator account to begin."
                );
                accountForm(true);
            });
        }
    }

    private void accountForm(boolean firstAdmin) {
        JTextField nameField = new JTextField();
        JTextField emailField = new JTextField();
        JPasswordField passwordField = new JPasswordField();
        JComboBox<String> roleBox = new JComboBox<>(new String[]{"Participant", "Creator"});

        JPanel form = UI.form();
        UI.field(form, "Name", nameField);
        UI.field(form, "Email", emailField);
        UI.field(form, "Password (8+ characters)", passwordField);
        if (!firstAdmin) {
            UI.field(form, "Role", roleBox);
        }

        while (true) {
            String dialogTitle = firstAdmin ? "Set up administrator" : "Create account";
            int choice = JOptionPane.showConfirmDialog(
                this, form, dialogTitle, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE
            );
            if (choice != JOptionPane.OK_OPTION) {
                if (firstAdmin) {
                    dispose();
                }
                return;
            }
            try {
                if (firstAdmin) {
                    users.setupAdmin(
                        nameField.getText(),
                        emailField.getText(),
                        new String(passwordField.getPassword())
                    );
                } else {
                    users.register(
                        nameField.getText(),
                        emailField.getText(),
                        new String(passwordField.getPassword()),
                        (String) roleBox.getSelectedItem()
                    );
                }
                email.setText(emailField.getText());
                password.setText("");
                JOptionPane.showMessageDialog(this, "Account created. You can now log in.");
                return;
            } catch (Exception e) {
                UI.error(this, e);
            }
        }
    }
}
