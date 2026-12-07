package quiz;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/**
 * Modal Swing dialog for taking a timed quiz with a background countdown thread
 * and automatic submission upon expiry.
 */
public class QuizWindow extends JDialog {

    private final User participant;
    private final Quiz quiz;
    private final QuizSession session;
    private final JLabel clockLabel = new JLabel();
    private final JLabel positionLabel = new JLabel();
    private final JTextArea questionArea = new JTextArea(5, 55);
    private final JRadioButton[] choiceButtons = new JRadioButton[4];
    private final ButtonGroup choiceGroup = new ButtonGroup();
    private final JButton previousButton;
    private final JButton nextButton;
    private final JButton submitButton;
    private final Thread countdownThread;
    private int currentIndex;
    private boolean saved;

    /**
     * Launches a timed quiz window for the given participant and approved quiz.
     *
     * @param owner parent desktop frame
     * @param participant signed-in Participant
     * @param quiz approved quiz with at least one question
     */
    public QuizWindow(JFrame owner, User participant, Quiz quiz) {
        super(owner, "Take quiz - " + quiz.title, true);
        if (quiz.questions.isEmpty()) {
            throw new IllegalArgumentException("This quiz has no questions.");
        }

        this.participant = participant;
        this.quiz = quiz;
        this.session = new QuizSession(quiz.durationSeconds);

        JPanel body = new JPanel(new BorderLayout(16, 16));
        body.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));

        JPanel header = new JPanel(new BorderLayout());
        header.add(positionLabel, BorderLayout.WEST);
        header.add(clockLabel, BorderLayout.EAST);
        clockLabel.setFont(clockLabel.getFont().deriveFont(Font.BOLD, 18f));
        body.add(header, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(12, 12));
        questionArea.setEditable(false);
        questionArea.setLineWrap(true);
        questionArea.setWrapStyleWord(true);
        questionArea.setFont(questionArea.getFont().deriveFont(18f));
        questionArea.setBackground(body.getBackground());
        center.add(new JScrollPane(questionArea), BorderLayout.NORTH);

        JPanel optionsPanel = new JPanel(new GridLayout(4, 1, 8, 8));
        for (int i = 0; i < 4; i++) {
            final int option = i;
            choiceButtons[i] = new JRadioButton();
            choiceGroup.add(choiceButtons[i]);
            optionsPanel.add(choiceButtons[i]);
            choiceButtons[i].addActionListener(event -> {
                if (!session.answer(currentIndex, option)) {
                    finish();
                } else {
                    updatePosition();
                }
            });
        }
        center.add(new JScrollPane(optionsPanel), BorderLayout.CENTER);
        body.add(center, BorderLayout.CENTER);

        JPanel actions = new JPanel();
        previousButton = UI.button("Previous", () -> {
            if (currentIndex > 0) {
                currentIndex--;
                showQuestion();
            }
        });
        nextButton = UI.button("Next", () -> {
            if (currentIndex < quiz.questions.size() - 1) {
                currentIndex++;
                showQuestion();
            }
        });
        submitButton = UI.button("Submit quiz", () -> {
            if (session.isFinished() || UI.confirm(this, "Submit now? Unanswered questions score zero.")) {
                finish();
            }
        });
        actions.add(previousButton);
        actions.add(nextButton);
        actions.add(submitButton);
        body.add(actions, BorderLayout.SOUTH);

        setContentPane(body);
        setSize(800, 540);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                if (session.isFinished()
                        || UI.confirm(QuizWindow.this, "Leaving submits your current answers. Continue?")) {
                    finish();
                }
            }
        });

        showQuestion();
        updateClock();

        // Background thread updates only synchronized session state; Swing UI updates run on EDT.
        countdownThread = new Thread(() -> {
            try {
                while (!session.isFinished()) {
                    Thread.sleep(200);
                    if (session.remainingSeconds() == 0) {
                        if (session.finish()) {
                            SwingUtilities.invokeLater(this::finish);
                        }
                        return;
                    }
                    SwingUtilities.invokeLater(this::updateClock);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "quiz-countdown");
        countdownThread.setDaemon(true);
        countdownThread.start();
    }

    private void updateClock() {
        int left = session.remainingSeconds();
        clockLabel.setText(String.format("Time left: %02d:%02d", left / 60, left % 60));
    }

    private void updatePosition() {
        positionLabel.setText(
            "Question " + (currentIndex + 1) + " / " + quiz.questions.size()
                + "    Answered: " + session.getAnswers().size()
        );
    }

    private void showQuestion() {
        Question current = quiz.questions.get(currentIndex);
        questionArea.setText(current.text);
        questionArea.setCaretPosition(0);
        choiceGroup.clearSelection();

        int selected = session.getAnswers().getOrDefault(currentIndex, -1);
        for (int i = 0; i < 4; i++) {
            choiceButtons[i].setText((char) ('A' + i) + ". " + current.options[i]);
            choiceButtons[i].setSelected(selected == i);
        }
        previousButton.setEnabled(currentIndex > 0);
        nextButton.setEnabled(currentIndex < quiz.questions.size() - 1);
        updatePosition();
    }

    private void finish() {
        if (saved) {
            return;
        }
        session.finish();
        countdownThread.interrupt();
        previousButton.setEnabled(false);
        nextButton.setEnabled(false);
        for (JRadioButton choice : choiceButtons) {
            choice.setEnabled(false);
        }
        submitButton.setText("Retry saving result");
        clockLabel.setText("Quiz finished");

        try {
            ResultDAO results = new ResultDAO();
            int attemptId = results.save(participant, quiz, session.getAnswers(), session.getTimeUsed());
            saved = true;
            dispose();
            UI.text(getOwner(), "Your result", results.report(participant, attemptId));
        } catch (Exception e) {
            UI.error(this, e);
        }
    }
}
