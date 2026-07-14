package com.jdc.speechtotext.ui;

import com.jdc.speechtotext.audio.MicrophoneCapture;
import com.jdc.speechtotext.audio.NetworkAudioCapture;
import com.jdc.speechtotext.engine.LanguageDetector;
import com.jdc.speechtotext.engine.SpeechEngine;
import com.jdc.speechtotext.export.DocumentExporter;
import com.jdc.speechtotext.history.SessionHistory;
import com.jdc.speechtotext.model.ModelManager;
import com.jdc.speechtotext.summary.TextSummarizer;
import com.jdc.speechtotext.translate.OfflineTranslator;

import javax.sound.sampled.*;
import javax.swing.*;
import javax.swing.border.TitledBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Highlighter;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

public class MainFrame extends JFrame {

    // --- Source panel ---
    private JRadioButton micRadio;
    private JRadioButton networkRadio;
    private JComboBox<String> micCombo;
    private JButton refreshMicButton;
    private JTextField ipField;
    private JTextField portField;
    private JComboBox<String> protocolCombo;
    private JComboBox<String> sttLangCombo;
    private JCheckBox timestampCheck;
    private JSlider noiseSlider;
    private JLabel noiseValueLabel;

    // --- Control ---
    private JButton startButton;
    private JButton stopButton;
    private JProgressBar vuMeter;

    // --- Transcription ---
    private JTextArea transcriptionArea;
    private JLabel partialLabel;
    private JLabel wordCountLabel;

    // --- Search bar ---
    private JPanel searchPanel;
    private JTextField searchField;
    private int lastSearchPos = 0;

    // --- Result ---
    private JTextArea resultArea;

    // --- Translation ---
    private JComboBox<String> srcLangCombo;
    private JComboBox<String> tgtLangCombo;

    // --- Action buttons ---
    private JButton saveButton;
    private JButton saveResultButton;
    private JButton translateButton;
    private JButton summarizeButton;
    private JButton historyButton;
    private JButton clearButton;

    // --- Status ---
    private JLabel statusLabel;
    private JProgressBar progressBar;

    // --- Engine ---
    private SpeechEngine speechEngine;
    private MicrophoneCapture micCapture;
    private NetworkAudioCapture netCapture;
    private OfflineTranslator translator;
    private TextSummarizer summarizer;

    private volatile boolean isRecording = false;
    private StringBuilder autoDetectBuffer = new StringBuilder();
    private boolean autoDetectDone = false;

    private static final String[] LANG_CODES = {"fr", "en", "nl", "de"};
    private static final String[] LANG_NAMES = {"Fran\u00e7ais", "English", "Nederlands", "Deutsch"};
    private static final String[] STT_CODES = {"auto", "fr", "en", "nl"};
    private static final String[] STT_NAMES = {"Auto-d\u00e9tection", "Fran\u00e7ais", "English", "Nederlands"};

    public MainFrame() {
        setTitle("TS2T \u2014 Speech to Text (Offline)");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1050, 850);
        setMinimumSize(new Dimension(850, 650));
        setLocationRelativeTo(null);

        try {
            java.net.URL iconUrl = getClass().getResource("/TS2T.png");
            if (iconUrl != null) {
                setIconImage(new ImageIcon(iconUrl).getImage());
            }
        } catch (Exception ignored) {
        }

        translator = new OfflineTranslator();
        summarizer = new TextSummarizer();

        initUI();
        registerKeyboardShortcuts();
        checkModel();
    }

    /* ========== UI CONSTRUCTION ========== */

    private void initUI() {
        JPanel mainPanel = new JPanel(new BorderLayout(8, 8));
        mainPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        mainPanel.add(createSourcePanel(), BorderLayout.NORTH);
        mainPanel.add(createCenterPanel(), BorderLayout.CENTER);
        mainPanel.add(createStatusPanel(), BorderLayout.SOUTH);

        setContentPane(mainPanel);
    }

    private JPanel createSourcePanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createEtchedBorder(), " Source Audio ",
                TitledBorder.LEFT, TitledBorder.TOP));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 6, 4, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // --- Row 0: Microphone ---
        micRadio = new JRadioButton("Microphone :", true);
        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0;
        panel.add(micRadio, gbc);

        micCombo = new JComboBox<>(getMicrophoneList());
        gbc.gridx = 1; gbc.weightx = 1.0;
        panel.add(micCombo, gbc);

        refreshMicButton = new JButton("\u21BB");
        refreshMicButton.setToolTipText("Rafra\u00eechir la liste des microphones");
        refreshMicButton.addActionListener(e -> refreshMicList());
        gbc.gridx = 2; gbc.weightx = 0;
        panel.add(refreshMicButton, gbc);

        // --- Row 1: Network ---
        networkRadio = new JRadioButton("R\u00e9seau (flux audio) :");
        gbc.gridx = 0; gbc.gridy = 1;
        panel.add(networkRadio, gbc);

        JPanel netPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        netPanel.add(new JLabel("IP :"));
        ipField = new JTextField("0.0.0.0", 12);
        ipField.setToolTipText("Adresse IP d'\u00e9coute (0.0.0.0 = toutes les interfaces)");
        netPanel.add(ipField);
        netPanel.add(new JLabel("Port :"));
        portField = new JTextField("5000", 6);
        netPanel.add(portField);
        netPanel.add(new JLabel("Protocole :"));
        protocolCombo = new JComboBox<>(new String[]{"UDP", "TCP"});
        netPanel.add(protocolCombo);
        gbc.gridx = 1; gbc.gridwidth = 2;
        panel.add(netPanel, gbc);
        gbc.gridwidth = 1;

        ButtonGroup group = new ButtonGroup();
        group.add(micRadio);
        group.add(networkRadio);

        // --- Row 2: Controls ---
        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));

        startButton = new JButton("\u25B6  D\u00e9marrer");
        startButton.setFont(startButton.getFont().deriveFont(Font.BOLD));
        stopButton = new JButton("\u23F9  Arr\u00eater");
        stopButton.setEnabled(false);
        startButton.addActionListener(e -> startRecording());
        stopButton.addActionListener(e -> stopRecording());

        controlPanel.add(startButton);
        controlPanel.add(stopButton);
        controlPanel.add(Box.createHorizontalStrut(6));

        // VU Meter
        vuMeter = new JProgressBar(0, 100);
        vuMeter.setPreferredSize(new Dimension(120, 18));
        vuMeter.setStringPainted(true);
        vuMeter.setString("0 %");
        vuMeter.setToolTipText("Niveau audio en temps r\u00e9el");
        controlPanel.add(vuMeter);
        controlPanel.add(Box.createHorizontalStrut(10));

        controlPanel.add(new JLabel("Langue TS2T :"));
        sttLangCombo = new JComboBox<>(STT_NAMES);
        sttLangCombo.setToolTipText("Langue de la reconnaissance vocale (Auto = d\u00e9tection automatique)");
        controlPanel.add(sttLangCombo);
        controlPanel.add(Box.createHorizontalStrut(6));

        timestampCheck = new JCheckBox("Horodatage", false);
        timestampCheck.setToolTipText("Ajouter l'heure devant chaque ligne");
        controlPanel.add(timestampCheck);

        gbc.gridx = 0; gbc.gridy = 2; gbc.gridwidth = 3;
        panel.add(controlPanel, gbc);

        // --- Row 3: Noise filter ---
        JPanel noisePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        noisePanel.add(new JLabel("Filtre de bruit :"));
        noiseSlider = new JSlider(0, 50, 0);
        noiseSlider.setPreferredSize(new Dimension(200, 24));
        noiseSlider.setToolTipText("0 = aucun filtre, 50 = filtre agressif");
        noiseValueLabel = new JLabel("Off");
        noiseSlider.addChangeListener(e -> {
            int val = noiseSlider.getValue();
            noiseValueLabel.setText(val == 0 ? "Off" : val + " %");
        });
        noisePanel.add(noiseSlider);
        noisePanel.add(noiseValueLabel);

        gbc.gridx = 0; gbc.gridy = 3; gbc.gridwidth = 3;
        panel.add(noisePanel, gbc);

        return panel;
    }

    private JPanel createCenterPanel() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));

        // --- Search bar (hidden by default) ---
        searchPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
        searchPanel.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Color.GRAY));
        searchPanel.add(new JLabel("\uD83D\uDD0D"));
        searchField = new JTextField(25);
        searchField.addActionListener(e -> findNext());
        searchPanel.add(searchField);
        JButton findNextBtn = new JButton("Suivant");
        findNextBtn.addActionListener(e -> findNext());
        searchPanel.add(findNextBtn);
        JButton findPrevBtn = new JButton("Pr\u00e9c\u00e9dent");
        findPrevBtn.addActionListener(e -> findPrevious());
        searchPanel.add(findPrevBtn);
        JButton closeSearchBtn = new JButton("\u2715");
        closeSearchBtn.addActionListener(e -> hideSearch());
        searchPanel.add(closeSearchBtn);
        searchPanel.setVisible(false);

        // --- Transcription (EDITABLE) ---
        transcriptionArea = new JTextArea();
        transcriptionArea.setEditable(true);
        transcriptionArea.setLineWrap(true);
        transcriptionArea.setWrapStyleWord(true);
        transcriptionArea.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        JScrollPane scrollPane = new JScrollPane(transcriptionArea);
        scrollPane.setBorder(BorderFactory.createTitledBorder("Transcription (modifiable)"));

        partialLabel = new JLabel(" ");
        partialLabel.setForeground(Color.GRAY);
        partialLabel.setFont(new Font("Segoe UI", Font.ITALIC, 12));
        partialLabel.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));

        wordCountLabel = new JLabel("Mots : 0 | Caract\u00e8res : 0");
        wordCountLabel.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        wordCountLabel.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));

        transcriptionArea.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { updateWordCount(); }
            public void removeUpdate(DocumentEvent e) { updateWordCount(); }
            public void changedUpdate(DocumentEvent e) { updateWordCount(); }
        });

        JPanel bottomInfo = new JPanel(new BorderLayout());
        bottomInfo.add(partialLabel, BorderLayout.WEST);
        bottomInfo.add(wordCountLabel, BorderLayout.EAST);

        JPanel transcriptionPanel = new JPanel(new BorderLayout());
        transcriptionPanel.add(searchPanel, BorderLayout.NORTH);
        transcriptionPanel.add(scrollPane, BorderLayout.CENTER);
        transcriptionPanel.add(bottomInfo, BorderLayout.SOUTH);

        // --- Action buttons ---
        JPanel actionPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        saveButton = new JButton("\uD83D\uDCBE Exporter (Ctrl+S)");
        saveButton.setToolTipText("Sauvegarder en TXT, DOCX ou PDF");
        summarizeButton = new JButton("\uD83D\uDCDD R\u00e9sumer (Ctrl+R)");
        historyButton = new JButton("\uD83D\uDCCB Historique");
        historyButton.setToolTipText("Voir les sessions pr\u00e9c\u00e9dentes");
        clearButton = new JButton("\uD83D\uDDD1 Effacer");

        saveButton.addActionListener(e -> saveTranscription());
        summarizeButton.addActionListener(e -> summarizeText());
        historyButton.addActionListener(e -> showHistory());
        clearButton.addActionListener(e -> clearAll());

        actionPanel.add(saveButton);
        actionPanel.add(summarizeButton);
        actionPanel.add(historyButton);
        actionPanel.add(clearButton);

        // --- Translation panel ---
        JPanel translatePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        translatePanel.add(new JLabel("De :"));
        srcLangCombo = new JComboBox<>(LANG_NAMES);
        srcLangCombo.setSelectedIndex(0);
        translatePanel.add(srcLangCombo);
        translatePanel.add(new JLabel(" Vers :"));
        tgtLangCombo = new JComboBox<>(LANG_NAMES);
        tgtLangCombo.setSelectedIndex(1);
        translatePanel.add(tgtLangCombo);
        translateButton = new JButton("\uD83C\uDF10 Traduire (Ctrl+T)");
        translateButton.addActionListener(e -> translateText());
        translatePanel.add(translateButton);

        JPanel topActions = new JPanel(new BorderLayout());
        topActions.add(actionPanel, BorderLayout.NORTH);
        topActions.add(translatePanel, BorderLayout.SOUTH);

        // --- Result area (EDITABLE) ---
        resultArea = new JTextArea();
        resultArea.setEditable(true);
        resultArea.setLineWrap(true);
        resultArea.setWrapStyleWord(true);
        resultArea.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        JScrollPane resultScroll = new JScrollPane(resultArea);
        resultScroll.setBorder(BorderFactory.createTitledBorder("R\u00e9sultat \u2014 Traduction / R\u00e9sum\u00e9 (modifiable)"));

        saveResultButton = new JButton("\uD83D\uDCBE Exporter r\u00e9sultat (Ctrl+Shift+S)");
        saveResultButton.addActionListener(e -> saveResult());
        JPanel resultBottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        resultBottom.add(saveResultButton);

        JPanel resultPanel = new JPanel(new BorderLayout());
        resultPanel.add(resultScroll, BorderLayout.CENTER);
        resultPanel.add(resultBottom, BorderLayout.SOUTH);

        // --- Split pane ---
        JPanel topHalf = new JPanel(new BorderLayout());
        topHalf.add(transcriptionPanel, BorderLayout.CENTER);
        topHalf.add(topActions, BorderLayout.SOUTH);

        JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, topHalf, resultPanel);
        splitPane.setResizeWeight(0.6);

        panel.add(splitPane, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createStatusPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 0));
        panel.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));

        statusLabel = new JLabel("Pr\u00eat \u2014 V\u00e9rification des mod\u00e8les Vosk...");

        JPanel rightPanel = new JPanel(new BorderLayout(8, 0));
        progressBar = new JProgressBar();
        progressBar.setPreferredSize(new Dimension(200, 18));
        progressBar.setVisible(false);
        rightPanel.add(progressBar, BorderLayout.WEST);

        JPanel creditBlock = new JPanel();
        creditBlock.setLayout(new BoxLayout(creditBlock, BoxLayout.Y_AXIS));

        JLabel creditLabel = new JLabel("by BTech 4Gp CIS");
        creditLabel.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        creditLabel.setForeground(Color.GRAY);
        creditLabel.setAlignmentX(Component.RIGHT_ALIGNMENT);
        creditBlock.add(creditLabel);

        JLabel emailLabel = new JLabel("<html><a href=''>basile.ameeuw@mil.be</a></html>");
        emailLabel.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        emailLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        emailLabel.setAlignmentX(Component.RIGHT_ALIGNMENT);
        emailLabel.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                try {
                    Desktop.getDesktop().mail(new java.net.URI("mailto:basile.ameeuw@mil.be"));
                } catch (Exception ex) { /* ignore */ }
            }
        });
        creditBlock.add(emailLabel);

        rightPanel.add(creditBlock, BorderLayout.EAST);

        panel.add(statusLabel, BorderLayout.CENTER);
        panel.add(rightPanel, BorderLayout.EAST);
        return panel;
    }

    /* ========== KEYBOARD SHORTCUTS ========== */

    private void registerKeyboardShortcuts() {
        JRootPane root = getRootPane();
        InputMap im = root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = root.getActionMap();

        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_S, KeyEvent.CTRL_DOWN_MASK), "save");
        am.put("save", new AbstractAction() {
            public void actionPerformed(ActionEvent e) { saveTranscription(); }
        });

        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_S, KeyEvent.CTRL_DOWN_MASK | KeyEvent.SHIFT_DOWN_MASK), "saveResult");
        am.put("saveResult", new AbstractAction() {
            public void actionPerformed(ActionEvent e) { saveResult(); }
        });

        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_T, KeyEvent.CTRL_DOWN_MASK), "translate");
        am.put("translate", new AbstractAction() {
            public void actionPerformed(ActionEvent e) { translateText(); }
        });

        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_R, KeyEvent.CTRL_DOWN_MASK), "summarize");
        am.put("summarize", new AbstractAction() {
            public void actionPerformed(ActionEvent e) { summarizeText(); }
        });

        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, KeyEvent.CTRL_DOWN_MASK), "toggleRecord");
        am.put("toggleRecord", new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                if (isRecording) stopRecording(); else startRecording();
            }
        });

        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_L, KeyEvent.CTRL_DOWN_MASK), "clear");
        am.put("clear", new AbstractAction() {
            public void actionPerformed(ActionEvent e) { clearAll(); }
        });

        // Ctrl+F : search
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_F, KeyEvent.CTRL_DOWN_MASK), "find");
        am.put("find", new AbstractAction() {
            public void actionPerformed(ActionEvent e) { toggleSearch(); }
        });

        // Escape : close search
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "closeSearch");
        am.put("closeSearch", new AbstractAction() {
            public void actionPerformed(ActionEvent e) { hideSearch(); }
        });
    }

    /* ========== SEARCH ========== */

    private void toggleSearch() {
        boolean show = !searchPanel.isVisible();
        searchPanel.setVisible(show);
        if (show) {
            searchField.requestFocusInWindow();
            searchField.selectAll();
        } else {
            clearHighlights();
        }
    }

    private void hideSearch() {
        searchPanel.setVisible(false);
        clearHighlights();
    }

    private void findNext() {
        String term = searchField.getText();
        if (term.isEmpty()) return;
        String text = transcriptionArea.getText().toLowerCase();
        String lowerTerm = term.toLowerCase();

        clearHighlights();

        int pos = text.indexOf(lowerTerm, lastSearchPos);
        if (pos == -1) {
            pos = text.indexOf(lowerTerm, 0);
        }
        if (pos >= 0) {
            transcriptionArea.setCaretPosition(pos);
            try {
                Highlighter hl = transcriptionArea.getHighlighter();
                hl.addHighlight(pos, pos + term.length(),
                        new DefaultHighlighter.DefaultHighlightPainter(new Color(255, 200, 0)));
            } catch (BadLocationException ignored) {
            }
            transcriptionArea.setSelectionStart(pos);
            transcriptionArea.setSelectionEnd(pos + term.length());
            lastSearchPos = pos + 1;
        } else {
            statusLabel.setText("Recherche : aucun r\u00e9sultat");
        }
    }

    private void findPrevious() {
        String term = searchField.getText();
        if (term.isEmpty()) return;
        String text = transcriptionArea.getText().toLowerCase();
        String lowerTerm = term.toLowerCase();

        clearHighlights();

        int searchFrom = Math.max(0, lastSearchPos - term.length() - 1);
        int pos = text.lastIndexOf(lowerTerm, searchFrom);
        if (pos == -1) {
            pos = text.lastIndexOf(lowerTerm);
        }
        if (pos >= 0) {
            transcriptionArea.setCaretPosition(pos);
            try {
                Highlighter hl = transcriptionArea.getHighlighter();
                hl.addHighlight(pos, pos + term.length(),
                        new DefaultHighlighter.DefaultHighlightPainter(new Color(255, 200, 0)));
            } catch (BadLocationException ignored) {
            }
            transcriptionArea.setSelectionStart(pos);
            transcriptionArea.setSelectionEnd(pos + term.length());
            lastSearchPos = pos;
        } else {
            statusLabel.setText("Recherche : aucun r\u00e9sultat");
        }
    }

    private void clearHighlights() {
        transcriptionArea.getHighlighter().removeAllHighlights();
        lastSearchPos = 0;
    }

    /* ========== WORD COUNT ========== */

    private void updateWordCount() {
        String text = transcriptionArea.getText().trim();
        int chars = text.length();
        int words = text.isEmpty() ? 0 : text.split("\\s+").length;
        wordCountLabel.setText("Mots : " + words + " | Caract\u00e8res : " + chars);
    }

    /* ========== MICROPHONE LISTING ========== */

    private String[] getMicrophoneList() {
        java.util.List<String> mics = new java.util.ArrayList<>();
        AudioFormat format = new AudioFormat(16000, 16, 1, true, false);
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

        for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
            try {
                Mixer mixer = AudioSystem.getMixer(mi);
                if (mixer.isLineSupported(info)) {
                    mics.add(mi.getName());
                }
            } catch (Exception ignored) {
            }
        }
        if (mics.isEmpty()) {
            mics.add("Aucun microphone d\u00e9tect\u00e9");
        }
        return mics.toArray(new String[0]);
    }

    private void refreshMicList() {
        micCombo.setModel(new DefaultComboBoxModel<>(getMicrophoneList()));
    }

    /* ========== VU METER ========== */

    private void updateVuMeter(int level) {
        SwingUtilities.invokeLater(() -> {
            vuMeter.setValue(level);
            vuMeter.setString(level + " %");
            if (level < 20) {
                vuMeter.setForeground(new Color(76, 175, 80));
            } else if (level < 50) {
                vuMeter.setForeground(new Color(255, 193, 7));
            } else {
                vuMeter.setForeground(new Color(244, 67, 54));
            }
        });
    }

    /* ========== MODEL CHECK ========== */

    private void checkModel() {
        SwingWorker<Boolean, String> worker = new SwingWorker<Boolean, String>() {
            @Override
            protected Boolean doInBackground() {
                return ModelManager.ensureModel(MainFrame.this, msg -> {
                    SwingUtilities.invokeLater(() -> statusLabel.setText(msg));
                }, pct -> {
                    SwingUtilities.invokeLater(() -> {
                        if (pct < 0) {
                            progressBar.setVisible(false);
                        } else {
                            progressBar.setVisible(true);
                            progressBar.setValue(pct);
                        }
                    });
                });
            }

            @Override
            protected void done() {
                try {
                    progressBar.setVisible(false);
                    if (get()) {
                        statusLabel.setText("Pr\u00eat \u2014 Mod\u00e8les charg\u00e9s");
                    } else {
                        statusLabel.setText("Attention : certains mod\u00e8les Vosk non disponibles");
                    }
                } catch (Exception e) {
                    statusLabel.setText("Erreur : " + e.getMessage());
                }
            }
        };
        worker.execute();
    }

    /* ========== RECORDING ========== */

    private void startRecording() {
        if (isRecording) return;

        String selectedCode = STT_CODES[sttLangCombo.getSelectedIndex()];
        final boolean useAutoDetect = "auto".equals(selectedCode);
        // Auto-detect defaults to FR; otherwise use the selected language
        final String sttLang = useAutoDetect ? "fr" : selectedCode;

        String modelPath = ModelManager.getModelPath(sttLang);
        if (modelPath == null) {
            JOptionPane.showMessageDialog(this,
                    "Mod\u00e8le Vosk (" + sttLang.toUpperCase() + ") introuvable.\n"
                            + "Relancez l'application pour le t\u00e9l\u00e9charger.",
                    "Erreur", JOptionPane.ERROR_MESSAGE);
            return;
        }

        isRecording = true;
        autoDetectBuffer.setLength(0);
        autoDetectDone = false;
        startButton.setEnabled(false);
        stopButton.setEnabled(true);
        sttLangCombo.setEnabled(false);
        noiseSlider.setEnabled(false);
        String displayLang = useAutoDetect ? "AUTO/FR" : sttLang.toUpperCase();
        statusLabel.setText("Pr\u00e9paration du moteur vocal (" + displayLang + ")...");

        final int noiseThreshold = noiseSlider.getValue();
        final SimpleDateFormat sdf = new SimpleDateFormat("[HH:mm:ss] ");

        new Thread(() -> {
            try {
                speechEngine = new SpeechEngine(modelPath);

                SwingUtilities.invokeLater(() ->
                    statusLabel.setText("\u25CF  Enregistrement en cours (" + displayLang + ") \u2014 Ready")
                );

                SpeechEngine.TextCallback callback = (text, isFinal) ->
                        SwingUtilities.invokeLater(() -> {
                            if (isFinal && !text.isEmpty()) {
                                String line = text;
                                if (timestampCheck.isSelected()) {
                                    line = sdf.format(new Date()) + line;
                                }
                                transcriptionArea.append(line + "\n");
                                transcriptionArea.setCaretPosition(
                                        transcriptionArea.getDocument().getLength());
                                partialLabel.setText(" ");

                                // Auto-detect language
                                if (useAutoDetect && !autoDetectDone) {
                                    autoDetectBuffer.append(text).append(" ");
                                    if (autoDetectBuffer.length() > 80) {
                                        autoDetectDone = true;
                                        String detected = LanguageDetector.detectSttLanguage(
                                                autoDetectBuffer.toString());
                                        if (detected != null && !detected.equals(sttLang)) {
                                            String detectedName = "fr".equals(detected) ? "Fran\u00e7ais"
                                                    : "nl".equals(detected) ? "Nederlands" : "English";
                                            statusLabel.setText("\u26A0 Langue d\u00e9tect\u00e9e : " + detectedName
                                                    + " \u2014 Red\u00e9marrez avec la bonne langue TS2T");
                                        }
                                    }
                                }
                            } else if (!isFinal && !text.isEmpty()) {
                                partialLabel.setText("\u2026 " + text);
                            }
                        });

                java.util.function.IntConsumer levelCb = level -> updateVuMeter(level);

                if (micRadio.isSelected()) {
                    String selectedMic = (String) micCombo.getSelectedItem();
                    micCapture = new MicrophoneCapture(selectedMic);
                    micCapture.start(speechEngine, callback, levelCb, noiseThreshold);
                } else {
                    int port;
                    try {
                        port = Integer.parseInt(portField.getText().trim());
                    } catch (NumberFormatException ex) {
                        throw new IllegalArgumentException("Port invalide");
                    }
                    String ip = ipField.getText().trim();
                    if (ip.isEmpty()) ip = "0.0.0.0";
                    boolean udp = "UDP".equals(protocolCombo.getSelectedItem());
                    netCapture = new NetworkAudioCapture(ip, port, udp);
                    netCapture.start(speechEngine, callback, levelCb, noiseThreshold);
                }
            } catch (Exception e) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Erreur : " + e.getMessage());
                    stopRecording();
                });
            }
        }, "RecordingThread").start();
    }

    private void stopRecording() {
        isRecording = false;

        if (micCapture != null) {
            micCapture.stop();
            micCapture = null;
        }
        if (netCapture != null) {
            netCapture.stop();
            netCapture = null;
        }
        if (speechEngine != null) {
            try { speechEngine.close(); } catch (Exception ignored) {}
            speechEngine = null;
        }

        startButton.setEnabled(true);
        stopButton.setEnabled(false);
        sttLangCombo.setEnabled(true);
        noiseSlider.setEnabled(true);
        partialLabel.setText(" ");
        vuMeter.setValue(0);
        vuMeter.setString("0 %");
        statusLabel.setText("Arr\u00eat\u00e9");

        // Auto-save session
        String text = transcriptionArea.getText().trim();
        if (!text.isEmpty()) {
            try {
                SessionHistory.saveSession(text);
            } catch (IOException ignored) {
            }
        }
    }

    /* ========== EXPORT ========== */

    private void saveTranscription() {
        exportText(transcriptionArea.getText().trim(), "transcription");
    }

    private void saveResult() {
        exportText(resultArea.getText().trim(), "resultat");
    }

    private void exportText(String text, String baseName) {
        if (text.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Aucun texte \u00e0 sauvegarder.",
                    "Info", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File(baseName + ".txt"));

        javax.swing.filechooser.FileNameExtensionFilter txtFilter =
                new javax.swing.filechooser.FileNameExtensionFilter("Fichier texte (*.txt)", "txt");
        javax.swing.filechooser.FileNameExtensionFilter docxFilter =
                new javax.swing.filechooser.FileNameExtensionFilter("Document Word (*.docx)", "docx");
        javax.swing.filechooser.FileNameExtensionFilter pdfFilter =
                new javax.swing.filechooser.FileNameExtensionFilter("Document PDF (*.pdf)", "pdf");

        chooser.addChoosableFileFilter(txtFilter);
        chooser.addChoosableFileFilter(docxFilter);
        chooser.addChoosableFileFilter(pdfFilter);
        chooser.setFileFilter(txtFilter);

        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File file = chooser.getSelectedFile();
            javax.swing.filechooser.FileFilter selected = chooser.getFileFilter();

            try {
                if (selected == pdfFilter || file.getName().toLowerCase().endsWith(".pdf")) {
                    if (!file.getName().toLowerCase().endsWith(".pdf")) {
                        file = new File(file.getAbsolutePath() + ".pdf");
                    }
                    DocumentExporter.exportPdf(text, file);
                } else if (selected == docxFilter || file.getName().toLowerCase().endsWith(".docx")) {
                    if (!file.getName().toLowerCase().endsWith(".docx")) {
                        file = new File(file.getAbsolutePath() + ".docx");
                    }
                    DocumentExporter.exportDocx(text, file);
                } else {
                    if (!file.getName().toLowerCase().endsWith(".txt")) {
                        file = new File(file.getAbsolutePath() + ".txt");
                    }
                    DocumentExporter.exportTxt(text, file);
                }
                statusLabel.setText("Export\u00e9 : " + file.getName());
            } catch (Exception e) {
                JOptionPane.showMessageDialog(this,
                        "Erreur d'export : " + e.getMessage(),
                        "Erreur", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    /* ========== HISTORY ========== */

    private void showHistory() {
        List<SessionHistory.SessionEntry> sessions = SessionHistory.listSessions();
        if (sessions.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Aucune session enregistr\u00e9e.",
                    "Historique", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        DefaultListModel<SessionHistory.SessionEntry> listModel = new DefaultListModel<>();
        for (SessionHistory.SessionEntry entry : sessions) {
            listModel.addElement(entry);
        }

        JList<SessionHistory.SessionEntry> list = new JList<>(listModel);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setVisibleRowCount(12);
        list.setFont(new Font("Segoe UI", Font.PLAIN, 12));

        JScrollPane scrollPane = new JScrollPane(list);
        scrollPane.setPreferredSize(new Dimension(600, 300));

        int result = JOptionPane.showConfirmDialog(this, scrollPane,
                "Historique des sessions (" + sessions.size() + ")",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (result == JOptionPane.OK_OPTION && list.getSelectedValue() != null) {
            try {
                String text = SessionHistory.loadSession(list.getSelectedValue().file);
                transcriptionArea.setText(text);
                statusLabel.setText("Session charg\u00e9e : " + list.getSelectedValue().date);
            } catch (IOException e) {
                JOptionPane.showMessageDialog(this,
                        "Erreur de chargement : " + e.getMessage(),
                        "Erreur", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    /* ========== TRANSLATION & SUMMARY ========== */

    private void translateText() {
        String text = transcriptionArea.getText().trim();
        if (text.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Aucun texte \u00e0 traduire.",
                    "Info", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        final String srcCode = LANG_CODES[srcLangCombo.getSelectedIndex()];
        final String tgtCode = LANG_CODES[tgtLangCombo.getSelectedIndex()];
        final String srcName = LANG_NAMES[srcLangCombo.getSelectedIndex()];
        final String tgtName = LANG_NAMES[tgtLangCombo.getSelectedIndex()];

        if (srcCode.equals(tgtCode)) {
            JOptionPane.showMessageDialog(this,
                    "Veuillez choisir deux langues diff\u00e9rentes.",
                    "Info", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        statusLabel.setText("Traduction " + srcName + " \u2192 " + tgtName + "...");

        SwingWorker<String, Void> worker = new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() {
                return translator.translate(text, srcCode, tgtCode);
            }

            @Override
            protected void done() {
                try {
                    resultArea.setText("=== TRADUCTION (" + srcName + " \u2192 " + tgtName + ") ===\n\n" + get());
                    statusLabel.setText("Traduction termin\u00e9e");
                } catch (Exception e) {
                    resultArea.setText("Erreur de traduction : " + e.getMessage());
                    statusLabel.setText("Erreur de traduction");
                }
            }
        };
        worker.execute();
    }

    private void summarizeText() {
        String text = transcriptionArea.getText().trim();
        if (text.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Aucun texte \u00e0 r\u00e9sumer.",
                    "Info", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        statusLabel.setText("R\u00e9sum\u00e9 en cours...");

        SwingWorker<String, Void> worker = new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() {
                return summarizer.summarize(text);
            }

            @Override
            protected void done() {
                try {
                    resultArea.setText("=== R\u00c9SUM\u00c9 (IA \u2014 Extractif) ===\n\n" + get());
                    statusLabel.setText("R\u00e9sum\u00e9 termin\u00e9");
                } catch (Exception e) {
                    resultArea.setText("Erreur de r\u00e9sum\u00e9 : " + e.getMessage());
                    statusLabel.setText("Erreur de r\u00e9sum\u00e9");
                }
            }
        };
        worker.execute();
    }

    private void clearAll() {
        transcriptionArea.setText("");
        resultArea.setText("");
        partialLabel.setText(" ");
        statusLabel.setText("Pr\u00eat");
        updateWordCount();
    }
}
