package quiz;

import java.awt.BorderLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;

/**
 * Modal Swing dialog allowing Creators and Administrators to create or edit quizzes and questions.
 */
public class QuizEditor extends JDialog {

    private final DatabaseOperations<Quiz> quizzes = new QuizDAO();
    private final JTextField titleField = new JTextField();
    private final JTextField categoryField = new JTextField();
    private final JSpinner durationSpinner = new JSpinner(new SpinnerNumberModel(120, 10, 7200, 10));
    private final DefaultListModel<Question> questions = new DefaultListModel<>();
    private final JList<Question> questionList = new JList<>(questions);
    private boolean saved;

    /**
     * Opens the quiz editor pre-populated with the supplied quiz fields and questions.
     *
     * @param owner parent desktop frame
     * @param actor acting Creator or Admin
     * @param quiz quiz model to create (id == 0) or edit
     */
    public QuizEditor(JFrame owner, User actor, Quiz quiz) {
        super(owner, quiz.id == 0 ? "Create quiz" : "Edit quiz", true);

        titleField.setText(quiz.title);
        categoryField.setText(quiz.category);
        durationSpinner.setValue(quiz.durationSeconds);
        for (Question question : quiz.questions) {
            questions.addElement(question);
        }

        JPanel body = new JPanel(new BorderLayout(10, 10));
        body.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel fields = UI.form();
        UI.field(fields, "Title", titleField);
        UI.field(fields, "Category", categoryField);
        UI.field(fields, "Duration (seconds)", durationSpinner);
        body.add(fields, BorderLayout.NORTH);

        questionList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        questionList.setFixedCellHeight(32);
        JScrollPane scrollPane = new JScrollPane(questionList);
        scrollPane.setBorder(BorderFactory.createTitledBorder("Questions"));
        body.add(scrollPane, BorderLayout.CENTER);

        JPanel actions = new JPanel();
        actions.add(UI.button("Add question", () -> editQuestion(-1)));
        actions.add(UI.button("Edit question", () -> editQuestion(selectedIndex())));
        actions.add(UI.button("Remove question", () -> {
            int index = selectedIndex();
            if (UI.confirm(this, "Remove this question?")) {
                questions.remove(index);
            }
        }));
        actions.add(UI.button("Save draft", () -> {
            durationSpinner.commitEdit();
            quiz.title = titleField.getText();
            quiz.category = categoryField.getText();
            quiz.durationSeconds = (Integer) durationSpinner.getValue();
            quiz.questions.clear();
            for (int i = 0; i < questions.size(); i++) {
                quiz.questions.add(questions.get(i));
            }
            if (quiz.id == 0) {
                quizzes.save(actor, quiz);
            } else {
                quizzes.update(actor, quiz);
            }
            saved = true;
            dispose();
        }));
        actions.add(UI.button("Cancel", () -> {
            if (UI.confirm(this, "Discard unsaved changes?")) {
                dispose();
            }
        }));
        body.add(actions, BorderLayout.SOUTH);

        setContentPane(body);
        setSize(850, 520);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                if (UI.confirm(QuizEditor.this, "Discard unsaved changes?")) {
                    dispose();
                }
            }
        });
    }

    /**
     * Returns whether the user saved the quiz before closing the dialog.
     *
     * @return {@code true} if saved
     */
    public boolean wasSaved() {
        return saved;
    }

    private int selectedIndex() {
        int index = questionList.getSelectedIndex();
        if (index < 0) {
            throw new IllegalArgumentException("Select a question first.");
        }
        return index;
    }

    private void editQuestion(int index) {
        Question existing = index < 0 ? null : questions.get(index);
        JTextArea textArea = new JTextArea(3, 35);
        textArea.setLineWrap(true);
        textArea.setWrapStyleWord(true);

        JTextField[] optionFields = new JTextField[4];
        JComboBox<String> correctBox = new JComboBox<>(new String[]{"A", "B", "C", "D"});

        JTextArea explanationArea = new JTextArea(3, 35);
        explanationArea.setLineWrap(true);
        explanationArea.setWrapStyleWord(true);

        JPanel form = UI.form();
        UI.field(form, "Question", new JScrollPane(textArea));
        for (int i = 0; i < 4; i++) {
            optionFields[i] = new JTextField(existing == null ? "" : existing.options[i]);
            UI.field(form, "Option " + (char) ('A' + i), optionFields[i]);
        }
        UI.field(form, "Correct answer", correctBox);
        UI.field(form, "Explanation / feedback", new JScrollPane(explanationArea));

        if (existing != null) {
            textArea.setText(existing.text);
            correctBox.setSelectedIndex(existing.correctAnswer);
            explanationArea.setText(existing.explanation);
        }

        String dialogTitle = index < 0 ? "Add question" : "Edit question";
        while (JOptionPane.showConfirmDialog(
                this, form, dialogTitle, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE)
                == JOptionPane.OK_OPTION) {
            try {
                String[] values = new String[4];
                for (int i = 0; i < 4; i++) {
                    values[i] = optionFields[i].getText();
                }
                Question question = new Question(
                    textArea.getText(), values, correctBox.getSelectedIndex(), explanationArea.getText()
                );
                if (index < 0) {
                    questions.addElement(question);
                } else {
                    questions.set(index, question);
                }
                return;
            } catch (IllegalArgumentException e) {
                UI.error(this, e);
            }
        }
    }
}
