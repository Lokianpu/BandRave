import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.ArrayList;

// ============================================================================
// GameWindow
// ============================================================================
class GameWindow extends JFrame {
    private final DataManager dataManager = new DataManager();
    private final GraphicsDevice graphicsDevice;
    private boolean isFullscreen = false;
    private Rectangle windowedBounds;

    public GameWindow() {
        graphicsDevice = GraphicsEnvironment
                .getLocalGraphicsEnvironment().getDefaultScreenDevice();
        setTitle("BandRave");
        setSize(800, 600);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setResizable(true);
        showMenu();
    }

    // ── Fullscreen toggle ────────────────────────────────────────────────
    public void toggleFullscreen() {
        if (isFullscreen) {
            graphicsDevice.setFullScreenWindow(null);
            dispose();
            setUndecorated(false);
            if (windowedBounds != null) setBounds(windowedBounds);
            else { setSize(800, 600); setLocationRelativeTo(null); }
            setVisible(true);
            isFullscreen = false;
        } else {
            windowedBounds = getBounds();
            if (!graphicsDevice.isFullScreenSupported()) {
                setExtendedState(JFrame.MAXIMIZED_BOTH);
                isFullscreen = true;
            } else {
                dispose();
                setUndecorated(true);
                setVisible(true);
                graphicsDevice.setFullScreenWindow(this);
                isFullscreen = true;
            }
        }
        SwingUtilities.invokeLater(() -> {
            getContentPane().requestFocusInWindow();
            for (Component c : getContentPane().getComponents())
                c.requestFocusInWindow();
        });
    }

    public boolean isFullscreen() { return isFullscreen; }

    public void setPanel(JPanel panel) {
        setContentPane(panel);
        revalidate();
        repaint();
    }

    public void showMenu()          { setPanel(new MenuPanel(this)); }
    public void showInstructions()  { setPanel(new InstructionsPanel(this)); }
    public void showLeaderboard()   { setPanel(new LeaderboardPanel(this)); }
    public void showSongSelection() { setPanel(new SongSelectionPanel(this)); }
    public void startGame(Song song){ setPanel(new GamePanel(this, song)); }

    public DataManager getDataManager() { return dataManager; }
}

// ============================================================================
// MenuPanel
// ============================================================================
class MenuPanel extends JPanel {
    private static final Font  TITLE_FONT  = new Font("Verdana", Font.BOLD, 70);
    private static final Font  BUTTON_FONT = new Font("Verdana", Font.BOLD, 20);
    private static final Color BG_COLOR    = Color.BLACK;
    private static final Color TITLE_COLOR = Color.WHITE;
    private static final Color BUTTON_FG   = Color.WHITE;
    private static final Color BUTTON_BG   = new Color(40, 40, 40);

    public MenuPanel(GameWindow window) {
        setLayout(new BorderLayout());
        setBackground(BG_COLOR);

        JLabel title = new JLabel("BANDRAVE", SwingConstants.CENTER);
        title.setFont(TITLE_FONT);
        title.setForeground(TITLE_COLOR);
        add(title, BorderLayout.NORTH);

        JPanel buttons = new JPanel(new GridLayout(4, 1, 10, 10));
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(50, 200, 50, 200));

        String[] labels = { "START", "LEADERBOARD", "INSTRUCTIONS", "EXIT" };
        for (String l : labels) {
            JButton b = makeBtn(l, BUTTON_FONT);
            switch (l) {
                case "START"        -> b.addActionListener(e -> window.showSongSelection());
                case "LEADERBOARD"  -> b.addActionListener(e -> window.showLeaderboard());
                case "INSTRUCTIONS" -> b.addActionListener(e -> window.showInstructions());
                case "EXIT"         -> b.addActionListener(e -> System.exit(0));
            }
            buttons.add(b);
        }
        add(buttons, BorderLayout.CENTER);
    }

    private JButton makeBtn(String text, Font font) {
        JButton b = new JButton(text);
        b.setFont(font);
        b.setForeground(BUTTON_FG);
        b.setBackground(BUTTON_BG);
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createLineBorder(Color.WHITE, 2));
        return b;
    }
}

// ============================================================================
// LeaderboardPanel
// ============================================================================
class LeaderboardPanel extends JPanel {
    private static final Font  TITLE_FONT  = new Font("Verdana", Font.BOLD, 40);
    private static final Font  BUTTON_FONT = new Font("Verdana", Font.BOLD, 20);
    private static final Font  TABLE_FONT  = new Font("Verdana", Font.PLAIN, 15);
    private static final Font  SEARCH_FONT = new Font("Verdana", Font.PLAIN, 15);
    private static final Font  SONG_FONT   = new Font("Verdana", Font.BOLD, 14);
    private static final Color BG          = Color.BLACK;
    private static final Color FG          = Color.WHITE;
    private static final Color BTN_BG      = new Color(40, 40, 40);

    private final GameWindow     window;
    private final JPanel         tableContainer;
    private final JLabel         songHeaderLabel;
    private String               currentSongTitle   = null;
    private String               currentSearchQuery = "";

    public LeaderboardPanel(GameWindow window) {
        this.window = window;
        setLayout(new BorderLayout(0, 10));
        setBackground(BG);
        setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 15));

        // Title
        JLabel title = new JLabel("LEADERBOARD", SwingConstants.CENTER);
        title.setFont(TITLE_FONT);
        title.setForeground(FG);
        add(title, BorderLayout.NORTH);

        // ── Split pane ───────────────────────────────────────────────────
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        split.setBackground(BG);
        split.setBorder(null);
        split.setDividerSize(6);
        split.setDividerLocation(200);
        split.setResizeWeight(0.0);

        // Left: song list
        List<String> songTitles = detectSongTitles();
        DefaultListModel<String> songModel = new DefaultListModel<>();
        for (String t : songTitles) songModel.addElement(t);

        JList<String> songList = new JList<>(songModel);
        songList.setBackground(BTN_BG);
        songList.setForeground(FG);
        songList.setSelectionBackground(new Color(60, 60, 60));
        songList.setSelectionForeground(FG);
        songList.setFont(SONG_FONT);
        songList.setFixedCellHeight(36);
        songList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        songList.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

        JScrollPane songScroll = new JScrollPane(songList);
        songScroll.setBorder(BorderFactory.createLineBorder(FG, 1));
        songScroll.getViewport().setBackground(BTN_BG);

        JPanel leftPanel = new JPanel(new BorderLayout(0, 4));
        leftPanel.setBackground(BG);
        JLabel songsLabel = new JLabel("SONGS", SwingConstants.CENTER);
        songsLabel.setFont(new Font("Verdana", Font.BOLD, 13));
        songsLabel.setForeground(new Color(180, 180, 180));
        leftPanel.add(songsLabel,  BorderLayout.NORTH);
        leftPanel.add(songScroll,  BorderLayout.CENTER);
        split.setLeftComponent(leftPanel);

        // Right: search + table
        songHeaderLabel = new JLabel("← Select a song", SwingConstants.CENTER);
        songHeaderLabel.setFont(new Font("Verdana", Font.BOLD, 16));
        songHeaderLabel.setForeground(new Color(180, 180, 180));

        JPanel searchRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        searchRow.setBackground(BG);
        JLabel searchLabel = new JLabel("Search:");
        searchLabel.setFont(SEARCH_FONT);
        searchLabel.setForeground(FG);
        searchRow.add(searchLabel);

        JTextField searchField = new JTextField(14);
        searchField.setFont(SEARCH_FONT);
        searchField.setBackground(BTN_BG);
        searchField.setForeground(FG);
        searchField.setCaretColor(FG);
        searchField.setBorder(BorderFactory.createLineBorder(FG, 1));
        searchRow.add(searchField);

        JButton searchBtn = makeBtn("SEARCH");
        searchBtn.addActionListener(e -> {
            currentSearchQuery = searchField.getText().trim();
            refreshTable();
        });
        searchRow.add(searchBtn);

        JButton clearBtn = makeBtn("CLEAR");
        clearBtn.addActionListener(e -> {
            searchField.setText("");
            currentSearchQuery = "";
            refreshTable();
        });
        searchRow.add(clearBtn);

        tableContainer = new JPanel(new BorderLayout());
        tableContainer.setBackground(BG);

        JPanel rightFull = new JPanel(new BorderLayout(0, 6));
        rightFull.setBackground(BG);
        rightFull.add(songHeaderLabel, BorderLayout.NORTH);
        JPanel searchAndTable = new JPanel(new BorderLayout(0, 4));
        searchAndTable.setBackground(BG);
        searchAndTable.add(searchRow,      BorderLayout.NORTH);
        searchAndTable.add(tableContainer, BorderLayout.CENTER);
        rightFull.add(searchAndTable, BorderLayout.CENTER);
        split.setRightComponent(rightFull);

        add(split, BorderLayout.CENTER);

        // Back button
        JButton backBtn = makeBtn("BACK");
        backBtn.setFont(BUTTON_FONT);
        backBtn.addActionListener(e -> window.showMenu());
        add(backBtn, BorderLayout.SOUTH);

        // Song selection listener
        songList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && songList.getSelectedValue() != null) {
                currentSongTitle   = songList.getSelectedValue();
                currentSearchQuery = "";
                searchField.setText("");
                songHeaderLabel.setText(currentSongTitle);
                songHeaderLabel.setForeground(FG);
                refreshTable();
            }
        });
        if (!songModel.isEmpty()) songList.setSelectedIndex(0);
    }

    private List<String> detectSongTitles() {
        List<String> titles = new ArrayList<>();
        File folder = new File("music");
        if (folder.exists()) {
            File[] files = folder.listFiles();
            if (files != null) {
                Arrays.sort(files);
                for (File f : files) {
                    if (f.getName().toLowerCase().endsWith(".wav")
                            && ChartParser.findChartForWav(f.getAbsolutePath()) != null) {
                        titles.add(f.getName().replaceAll("(?i)\\.wav$", ""));
                    }
                }
            }
        }
        return titles;
    }

    private JButton makeBtn(String text) {
        JButton b = new JButton(text);
        b.setFont(new Font("Verdana", Font.BOLD, 14));
        b.setForeground(FG);
        b.setBackground(BTN_BG);
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createLineBorder(FG, 1));
        return b;
    }

    private void refreshTable() {
        tableContainer.removeAll();

        if (currentSongTitle == null) {
            JLabel hint = new JLabel("Select a song from the list.", SwingConstants.CENTER);
            hint.setFont(new Font("Verdana", Font.ITALIC, 15));
            hint.setForeground(new Color(180, 180, 180));
            tableContainer.add(hint, BorderLayout.CENTER);
            tableContainer.revalidate();
            tableContainer.repaint();
            return;
        }

        List<String[]> rows = currentSearchQuery.isEmpty()
                ? window.getDataManager().getSortedLeaderboard(currentSongTitle)
                : window.getDataManager().searchPlayersByName(currentSongTitle, currentSearchQuery);

        if (rows.isEmpty()) {
            String msg = currentSearchQuery.isEmpty()
                    ? "No scores yet for \"" + currentSongTitle + "\"."
                    : "No players found for \"" + currentSearchQuery + "\".";
            JLabel empty = new JLabel(msg, SwingConstants.CENTER);
            empty.setFont(new Font("Verdana", Font.ITALIC, 15));
            empty.setForeground(FG);
            tableContainer.add(empty, BorderLayout.CENTER);
        } else {
            String[] cols = { "#", "Player", "High Score" };
            Object[][] data = new Object[rows.size()][3];
            for (int i = 0; i < rows.size(); i++) {
                data[i][0] = i + 1;
                data[i][1] = rows.get(i)[0];
                data[i][2] = rows.get(i)[1];
            }
            DefaultTableModel model = new DefaultTableModel(data, cols) {
                @Override public boolean isCellEditable(int r, int c) { return false; }
            };
            JTable displayTable = new JTable(model);
            // Read-only display: row selection and interaction fully disabled
            displayTable.setRowSelectionAllowed(false);
            displayTable.setColumnSelectionAllowed(false);
            displayTable.setCellSelectionEnabled(false);
            displayTable.setFocusable(false);
            displayTable.setBackground(BTN_BG);
            displayTable.setForeground(FG);
            displayTable.setFont(TABLE_FONT);
            displayTable.setGridColor(new Color(80, 80, 80));
            displayTable.setRowHeight(28);
            displayTable.getTableHeader().setBackground(BTN_BG);
            displayTable.getTableHeader().setForeground(FG);
            displayTable.getTableHeader().setFont(new Font("Verdana", Font.BOLD, 15));
            displayTable.getColumnModel().getColumn(0).setPreferredWidth(40);
            displayTable.getColumnModel().getColumn(1).setPreferredWidth(280);
            displayTable.getColumnModel().getColumn(2).setPreferredWidth(120);
            JScrollPane scroll = new JScrollPane(displayTable);
            scroll.getViewport().setBackground(BTN_BG);
            scroll.setBorder(BorderFactory.createLineBorder(FG, 1));
            tableContainer.add(scroll, BorderLayout.CENTER);
        }
        tableContainer.revalidate();
        tableContainer.repaint();
    }
}

// ============================================================================
// InstructionsPanel
// ============================================================================
class InstructionsPanel extends JPanel {
    private static final Font  TITLE_FONT  = new Font("Verdana", Font.BOLD, 40);
    private static final Font  TEXT_FONT   = new Font("Verdana", Font.BOLD, 18);
    private static final Font  BUTTON_FONT = new Font("Verdana", Font.BOLD, 20);
    private static final Color BG_COLOR    = Color.BLACK;
    private static final Color TITLE_COLOR = Color.WHITE;
    private static final Color TEXT_COLOR  = Color.WHITE;
    private static final Color BUTTON_FG   = Color.WHITE;
    private static final Color BUTTON_BG   = new Color(40, 40, 40);

    public InstructionsPanel(GameWindow window) {
        setLayout(new BorderLayout());
        setBackground(BG_COLOR);

        JLabel title = new JLabel("HOW TO PLAY", SwingConstants.CENTER);
        title.setFont(TITLE_FONT);
        title.setForeground(TITLE_COLOR);
        add(title, BorderLayout.NORTH);

        JTextArea text = new JTextArea(
                "\n 1. CONTROLS: Use [ D ] [ F ] [ H ] [ J ] keys.\n" +
                        " 2. TIMING: Hit notes when they reach the white line.\n" +
                        " 3. COMBO: Don't miss to multiply your score!\n" +
                        " 4. CHORDS: Multiple notes may fall at the same time!\n" +
                        " 5. BURSTS: Watch out for rapid note sequences!\n" +
                        " 6. PAUSE: Press [ ESC ] or click PAUSE button to pause.\n" +
                        " 7. FULLSCREEN: Press [ F11 ] to toggle fullscreen mode."
        );
        text.setEditable(false);
        text.setFont(TEXT_FONT);
        text.setBackground(BG_COLOR);
        text.setForeground(TEXT_COLOR);
        text.setCaretColor(TEXT_COLOR);
        text.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        add(text, BorderLayout.CENTER);

        JButton backBtn = new JButton("BACK");
        backBtn.setFont(BUTTON_FONT);
        backBtn.setForeground(BUTTON_FG);
        backBtn.setBackground(BUTTON_BG);
        backBtn.setFocusPainted(false);
        backBtn.setBorder(BorderFactory.createLineBorder(Color.WHITE, 2));
        backBtn.addActionListener(e -> window.showMenu());
        add(backBtn, BorderLayout.SOUTH);
    }
}

// ============================================================================
// SongSelectionPanel
// ============================================================================
class SongSelectionPanel extends JPanel {
    private static final Font  TITLE_FONT  = new Font("Verdana", Font.BOLD, 40);
    private static final Font  BUTTON_FONT = new Font("Verdana", Font.BOLD, 20);
    private static final Font  LIST_FONT   = new Font("Verdana", Font.BOLD, 17);
    private static final Color BG          = Color.BLACK;
    private static final Color FG          = Color.WHITE;
    private static final Color BTN_BG      = new Color(40, 40, 40);
    private static final Color SEL_BG      = new Color(70, 70, 70);

    public SongSelectionPanel(GameWindow window) {
        setLayout(new BorderLayout(0, 10));
        setBackground(BG);
        setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 15));

        JLabel title = new JLabel("SELECT SONG", SwingConstants.CENTER);
        title.setFont(TITLE_FONT);
        title.setForeground(FG);
        add(title, BorderLayout.NORTH);

        // Build song list — only songs that have a matching .chart file
        DefaultListModel<Song> model = new DefaultListModel<>();
        File folder = new File("music");
        if (folder.exists()) {
            File[] files = folder.listFiles();
            if (files != null) {
                Arrays.sort(files);
                for (File f : files) {
                    if (f.getName().toLowerCase().endsWith(".wav")
                            && ChartParser.findChartForWav(f.getAbsolutePath()) != null) {
                        model.addElement(new Song(
                                f.getName().replaceAll("(?i)\\.wav$", ""),
                                f.getAbsolutePath()));
                    }
                }
            }
        }

        JList<Song> list = new JList<>(model);
        list.setBackground(BTN_BG);
        list.setForeground(FG);
        list.setSelectionBackground(SEL_BG);
        list.setSelectionForeground(FG);
        list.setFixedCellHeight(44);
        list.setFont(LIST_FONT);
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(
                    JList<?> l, Object value, int idx, boolean sel, boolean focus) {
                JLabel lbl = (JLabel) super.getListCellRendererComponent(l, value, idx, sel, focus);
                lbl.setText(((Song) value).getTitle());
                lbl.setFont(LIST_FONT);
                lbl.setForeground(FG);
                lbl.setBackground(sel ? SEL_BG : BTN_BG);
                lbl.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
                lbl.setOpaque(true);
                return lbl;
            }
        });

        Component listOrEmpty;
        if (model.isEmpty()) {
            JLabel hint = new JLabel(
                    "<html><center>No playable songs found.<br>" +
                            "Add a .wav file and its .chart file to the <b>music/</b> folder.</center></html>",
                    SwingConstants.CENTER);
            hint.setFont(new Font("Verdana", Font.PLAIN, 15));
            hint.setForeground(FG);
            hint.setBackground(BTN_BG);
            hint.setOpaque(true);
            listOrEmpty = hint;
        } else {
            listOrEmpty = list;
        }

        JScrollPane scroll = new JScrollPane(listOrEmpty);
        scroll.setBorder(BorderFactory.createLineBorder(FG, 1));
        scroll.getViewport().setBackground(BTN_BG);
        add(scroll, BorderLayout.CENTER);

        // Bottom buttons
        JPanel bottom = new JPanel(new GridLayout(1, 2, 10, 0));
        bottom.setBackground(BG);

        JButton backBtn = makeBtn("BACK");
        backBtn.addActionListener(e -> window.showMenu());
        bottom.add(backBtn);

        JButton playBtn = makeBtn("PLAY");
        playBtn.addActionListener(e -> {
            Song selected = list.getSelectedValue();
            if (selected != null) window.startGame(selected);
            else JOptionPane.showMessageDialog(this,
                    "Please select a song first.", "No Song Selected",
                    JOptionPane.WARNING_MESSAGE);
        });
        bottom.add(playBtn);
        add(bottom, BorderLayout.SOUTH);

        // Double-click / Enter to play
        list.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && list.getSelectedValue() != null)
                    window.startGame(list.getSelectedValue());
            }
        });
        list.addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER && list.getSelectedValue() != null)
                    window.startGame(list.getSelectedValue());
            }
        });
    }

    private JButton makeBtn(String text) {
        JButton b = new JButton(text);
        b.setFont(BUTTON_FONT);
        b.setForeground(Color.WHITE);
        b.setBackground(new Color(40, 40, 40));
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createLineBorder(Color.WHITE, 2));
        return b;
    }
}

// ============================================================================
// GamePanel
// ============================================================================
class GamePanel extends JPanel implements ActionListener {

    // ── Layout / render constants ─────────────────────────────────────────
    private static final int LOGICAL_WIDTH      = 800;
    private static final int LOGICAL_HEIGHT     = 600;
    private static final int LANE_COUNT         = 4;
    private static final int LANE_WIDTH         = 100;
    private static final int LANE_START_X       = 200;
    private static final int LANE_CENTER_OFFSET = 50;
    private static final int HIT_LINE_Y         = 500;
    private static final int HIT_ZONE_HEIGHT    = 40;
    private static final int HIT_ZONE_Y         = 480;
    private static final int NOTE_SIZE          = 55;

    // ── Fonts ─────────────────────────────────────────────────────────────
    private static final Font SCORE_FONT    = new Font("Verdana", Font.BOLD, 20);
    private static final Font PAUSE_FONT    = new Font("Verdana", Font.BOLD, 40);
    private static final Font BUTTON_FONT   = new Font("Verdana", Font.BOLD, 16);
    private static final Font COUNTDOWN_FONT= new Font("Verdana", Font.BOLD, 120);

    // ── State ─────────────────────────────────────────────────────────────
    private final GameWindow   window;
    private final Song         currentSong;
    private final SoundManager sm;
    private final Timer        timer;
    private       GameEngine   engine;
    private boolean            paused       = false;

    // Countdown
    private int     countdownValue = 0;
    private boolean countingDown   = false;
    private Timer   countdownTimer;

    // Double-buffer: we draw into this image each frame to eliminate flicker
    private BufferedImage offscreen;

    public GamePanel(GameWindow window, Song song) {
        this.window      = window;
        this.currentSong = song;
        this.sm          = new SoundManager();
        this.timer       = new Timer(16, this);   // ~60 fps

        setLayout(new BorderLayout());
        setBackground(Color.BLACK);
        setFocusable(true);

        // Guard: chart must exist (SongSelectionPanel only shows charted songs,
        // but we defend here in case of any edge-case navigation path).
        String chartPath = (song != null)
                ? ChartParser.findChartForWav(song.getPath()) : null;
        if (chartPath == null) {
            JOptionPane.showMessageDialog(window,
                    "No chart file found for \""
                            + (song != null ? song.getTitle() : "unknown") + "\".\n"
                            + "Please add a .chart file to the music/ folder.",
                    "Missing Chart File", JOptionPane.ERROR_MESSAGE);
            SwingUtilities.invokeLater(window::showSongSelection);
            return;
        }

        ChartParser.ChartData chartData = ChartParser.parse(chartPath);
        if (chartData == null || chartData.noteLines.isEmpty()) {
            JOptionPane.showMessageDialog(window,
                    "Chart file for \"" + song.getTitle() + "\" could not be parsed or is empty.",
                    "Invalid Chart", JOptionPane.ERROR_MESSAGE);
            SwingUtilities.invokeLater(window::showSongSelection);
            return;
        }

        engine = new GameEngine(sm, chartData);

        // Game render area (transparent — actual drawing done in paintComponent)
        JPanel gameArea = new JPanel() {
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                renderGame(g);
            }
        };
        gameArea.setOpaque(false);
        gameArea.setFocusable(false);
        add(gameArea, BorderLayout.CENTER);

        // Top bar (pause button)
        JPanel topPanel = new JPanel(new BorderLayout());
        topPanel.setBackground(Color.BLACK);
        topPanel.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        JButton pauseBtn = new JButton("PAUSE");
        pauseBtn.setFont(BUTTON_FONT);
        pauseBtn.setForeground(Color.WHITE);
        pauseBtn.setBackground(new Color(40, 40, 40));
        pauseBtn.setFocusPainted(false);
        pauseBtn.setBorder(BorderFactory.createLineBorder(Color.WHITE, 2));
        pauseBtn.addActionListener(e -> { if (!countingDown) showPauseDialog(); });
        topPanel.add(pauseBtn, BorderLayout.EAST);
        add(topPanel, BorderLayout.NORTH);

        setupKeyBindings();

        if (!sm.loadMusic(song.getPath())) {
            JOptionPane.showMessageDialog(window,
                    "Could not load audio for \"" + song.getTitle() + "\".\n"
                            + "Make sure the .wav file is in the music/ folder.",
                    "Audio Error", JOptionPane.WARNING_MESSAGE);
        }

        // 3-second countdown, then start music + engine together
        startCountdown(() -> {
            long musicOrigin = sm.startMusicAndGetOriginMs();
            engine.startWithOrigin(musicOrigin);
            timer.start();
        });

        SwingUtilities.invokeLater(this::requestFocusInWindow);
    }

    // ── Countdown ────────────────────────────────────────────────────────

    private void startCountdown(Runnable onDone) {
        countingDown   = true;
        countdownValue = 3;
        repaint();
        countdownTimer = new Timer(1000, null);
        countdownTimer.addActionListener(e -> {
            countdownValue--;
            if (countdownValue <= 0) {
                countdownTimer.stop();
                countingDown   = false;
                countdownValue = 0;
                onDone.run();
            }
            repaint();
        });
        countdownTimer.setInitialDelay(1000);
        countdownTimer.start();
    }

    // ── Key bindings ─────────────────────────────────────────────────────

    private void setupKeyBindings() {
        InputMap  im = getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = getActionMap();

        bindLane(im, am, KeyEvent.VK_D, 0);
        bindLane(im, am, KeyEvent.VK_F, 1);
        bindLane(im, am, KeyEvent.VK_H, 2);
        bindLane(im, am, KeyEvent.VK_J, 3);

        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "pause");
        am.put("pause", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) {
                if (!countingDown) showPauseDialog();
            }
        });

        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_F11, 0), "fullscreen");
        am.put("fullscreen", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) {
                window.toggleFullscreen();
            }
        });
    }

    private void bindLane(InputMap im, ActionMap am, int vk, int lane) {
        String pressKey   = "lane" + lane + "press";
        String releaseKey = "lane" + lane + "release";
        im.put(KeyStroke.getKeyStroke(vk, 0, false), pressKey);
        am.put(pressKey, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) {
                if (!paused && engine != null) engine.processInput(lane);
            }
        });
        im.put(KeyStroke.getKeyStroke(vk, 0, true), releaseKey);
        am.put(releaseKey, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) {
                if (engine != null) engine.processRelease(lane);
            }
        });
    }

    // ── Pause dialog ─────────────────────────────────────────────────────

    private void showPauseDialog() {
        paused = true;
        engine.pause();
        sm.stopMusic();

        String[] options = { "CONTINUE", "RESTART", "BACK TO MENU" };
        int choice = JOptionPane.showOptionDialog(this,
                "Game Paused\nScore: " + engine.getScore()
                        + "\nCombo: " + engine.getCombo(),
                "PAUSED", JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE, null, options, options[0]);

        if (choice == 0) {
            startCountdown(() -> {
                paused = false;
                engine.resume();
                sm.resumeMusic();
                SwingUtilities.invokeLater(this::requestFocusInWindow);
            });
        } else if (choice == 1) {
            timer.stop();
            sm.stopMusic();
            window.startGame(currentSong);
        } else {
            timer.stop();
            sm.stopMusic();
            window.showMenu();
        }
    }

    // ── Score save / game over dialogs ────────────────────────────────────

    private void showLifeGameOver() {
        String[] options = { "RETRY", "SONG SELECT" };
        int choice = JOptionPane.showOptionDialog(this,
                "GAME OVER!\n\nYou ran out of lives.\nFinal Score: " + engine.getScore(),
                "GAME OVER", JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
        if (choice == 0) window.startGame(currentSong);
        else             window.showSongSelection();
    }

    private void handleGameOver() {
        int    finalScore = engine.getScore();
        String songTitle  = (currentSong != null) ? currentSong.getTitle() : "Unknown";

        while (true) {
            String name = JOptionPane.showInputDialog(this,
                    "Game Over!\nSong: " + songTitle
                            + "\nFinal Score: " + finalScore + "\n\nEnter your name:",
                    "SAVE SCORE", JOptionPane.PLAIN_MESSAGE);
            if (name == null) break;
            name = name.trim();
            if (name.isEmpty()) {
                JOptionPane.showMessageDialog(this,
                        "Username cannot be empty. Please enter a valid name.",
                        "Invalid Name", JOptionPane.WARNING_MESSAGE);
                continue;
            }

            int existingScore = window.getDataManager().getPlayerScore(songTitle, name);
            if (existingScore > 0) {
                String msg = "\"" + name + "\" already has a score for this song.\n"
                        + "Current Best: " + existingScore + "\n"
                        + "Your Score:   " + finalScore + "\n\n"
                        + (finalScore > existingScore
                        ? "New high score! This will be saved."
                        : "Your score did not beat the current best.")
                        + "\n\nContinue with this name or change it?";
                String[] opts = { "CONTINUE", "CHANGE NAME" };
                int ch = JOptionPane.showOptionDialog(this, msg,
                        "Score Check", JOptionPane.DEFAULT_OPTION,
                        JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
                if (ch == 0) {
                    window.getDataManager().addScore(songTitle, name, finalScore);
                    int saved = window.getDataManager().getPlayerScore(songTitle, name);
                    JOptionPane.showMessageDialog(this,
                            "Saved!\n\nPlayer: " + name
                                    + "\nBest for \"" + songTitle + "\": " + saved,
                            "Score Saved", JOptionPane.INFORMATION_MESSAGE);
                    break;
                } else if (ch != 1) break; // closed dialog
            } else {
                window.getDataManager().addScore(songTitle, name, finalScore);
                JOptionPane.showMessageDialog(this,
                        "Score saved!\n\nPlayer: " + name
                                + "\nSong: " + songTitle
                                + "\nScore: " + finalScore,
                        "Score Saved", JOptionPane.INFORMATION_MESSAGE);
                break;
            }
        }
        window.showMenu();
    }

    // ── Game loop (ActionListener) ────────────────────────────────────────

    @Override
    public void actionPerformed(ActionEvent e) {
        if (countingDown) { repaint(); return; }
        if (!paused && engine != null) {
            engine.update();
            if (engine.isGameOver()) {
                timer.stop();
                sm.stopMusic();
                showLifeGameOver();
                return;
            }
            if (engine.isFinished()) {
                timer.stop();
                sm.stopMusic();
                handleGameOver();
            }
        }
        repaint();
    }

    // ── Rendering ─────────────────────────────────────────────────────────

    /**
     * All game drawing goes into an off-screen BufferedImage (double-buffer)
     * then is blitted to the real Graphics in one call — eliminates tearing.
     */
    private void renderGame(Graphics g) {
        int pw = getWidth();
        int ph = getHeight();
        if (pw <= 0 || ph <= 0) return;

        // Allocate / reallocate off-screen buffer only when size changes
        if (offscreen == null || offscreen.getWidth() != pw || offscreen.getHeight() != ph)
            offscreen = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB);

        Graphics2D g2 = offscreen.createGraphics();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,   RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            // Scale logical → physical
            double scaleX = pw / (double) LOGICAL_WIDTH;
            double scaleY = ph / (double) LOGICAL_HEIGHT;
            g2.scale(scaleX, scaleY);

            // Background
            g2.setColor(Color.BLACK);
            g2.fillRect(0, 0, LOGICAL_WIDTH, LOGICAL_HEIGHT);

            // Lane columns
            for (int i = 0; i < LANE_COUNT; i++) {
                g2.setColor(Color.DARK_GRAY);
                g2.drawRect(LANE_START_X + i * LANE_WIDTH, 0, LANE_WIDTH, LOGICAL_HEIGHT);
                g2.setColor(new Color(255, 255, 255, 50));
                g2.fillRect(LANE_START_X + i * LANE_WIDTH, HIT_ZONE_Y, LANE_WIDTH, HIT_ZONE_HEIGHT);
            }

            if (engine == null) {
                // Nothing to draw yet
                g.drawImage(offscreen, 0, 0, null);
                return;
            }

            // Long note bodies (pill / bar)
            for (Note n : engine.getActiveNotes()) {
                if (!n.isLongNote()) continue;
                int headY = n.getY();
                int tailY = n.getTailY();
                int cx    = LANE_START_X + LANE_CENTER_OFFSET + n.getLane() * LANE_WIDTH;
                int top   = Math.min(headY, tailY);
                int bodyH = Math.max(Math.abs(headY - tailY), NOTE_SIZE);
                int pillX = cx - NOTE_SIZE / 2;
                Color base  = laneColor(n.getLane());
                int   alpha = n.isHoldComplete() ? 50 : (n.isHoldActive() ? 180 : 110);
                g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), alpha));
                g2.fillRoundRect(pillX, top, NOTE_SIZE, bodyH, NOTE_SIZE, NOTE_SIZE);
                int borderAlpha = n.isHoldActive() ? 230 : 160;
                g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), borderAlpha));
                g2.setStroke(new BasicStroke(2f));
                g2.drawRoundRect(pillX, top, NOTE_SIZE, bodyH, NOTE_SIZE, NOTE_SIZE);
            }

            // Note heads
            for (Note n : engine.getActiveNotes()) {
                if (n.isHoldComplete()) continue;
                Color base = laneColor(n.getLane());
                int cx = LANE_START_X + LANE_CENTER_OFFSET + n.getLane() * LANE_WIDTH;
                int y  = n.getY();
                if (n.isLongNote() && n.isHoldActive()) {
                    g2.setColor(base.brighter());
                    g2.fillOval(cx - NOTE_SIZE/2, y - NOTE_SIZE/2, NOTE_SIZE, NOTE_SIZE);
                    g2.setColor(Color.WHITE);
                    g2.setStroke(new BasicStroke(2.5f));
                    g2.drawOval(cx - NOTE_SIZE/2, y - NOTE_SIZE/2, NOTE_SIZE, NOTE_SIZE);
                } else {
                    g2.setColor(base);
                    g2.fillOval(cx - NOTE_SIZE/2, y - NOTE_SIZE/2, NOTE_SIZE, NOTE_SIZE);
                }
            }

            // Judgement effects
            for (JudgementEffect eff : engine.getJudgementEffects()) {
                String label;
                Color  color;
                switch (eff.getType()) {
                    case PERFECT -> { label = "PERFECT"; color = new Color(255, 220,  50); }
                    case GOOD    -> { label = "GOOD";    color = new Color( 80, 200, 120); }
                    case EARLY   -> { label = "EARLY";   color = new Color( 80, 180, 255); }
                    default      -> { label = "MISS";    color = new Color(220,  60,  60); }
                }
                float alpha = eff.getAlpha();
                float scale = eff.getScale();
                int   cx    = eff.getX();
                int   cy    = eff.getCurrentY();
                Font  f     = new Font("Verdana", Font.BOLD, (int)(22 * scale));
                g2.setFont(f);
                FontMetrics fm = g2.getFontMetrics();
                int tw = fm.stringWidth(label);
                g2.setColor(new Color(0, 0, 0, (int)(180 * alpha)));
                g2.drawString(label, cx - tw / 2 + 2, cy + 2);
                g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(),
                        (int)(255 * alpha)));
                g2.drawString(label, cx - tw / 2, cy);
            }

            // HUD: hearts
            final int heartSize = 20;
            final int heartGap  = 6;
            final int heartsX   = 20;
            final int heartsY   = 20;
            int livesCount = engine.getLives();
            int maxLives   = engine.getMaxLives();
            for (int i = 0; i < maxLives; i++) {
                int hx = heartsX + i * (heartSize + heartGap);
                drawHeart(g2, hx, heartsY, heartSize, i < livesCount);
            }

            // Regen progress bar
            int regenHits = engine.getConsecutiveHits() % 20;
            int barWidth  = maxLives * (heartSize + heartGap) - heartGap;
            int barY      = heartsY + heartSize + 4;
            g2.setColor(new Color(60, 60, 60));
            g2.fillRoundRect(heartsX, barY, barWidth, 5, 3, 3);
            if (regenHits > 0 && livesCount < maxLives) {
                int filled = (int)((regenHits / 20.0) * barWidth);
                g2.setColor(new Color(80, 220, 120));
                g2.fillRoundRect(heartsX, barY, filled, 5, 3, 3);
            }

            // Score + combo + tier label
            g2.setFont(SCORE_FONT);
            g2.setColor(Color.WHITE);
            g2.drawString("Score: " + engine.getScore(), 20, barY + 5 + 22);
            g2.drawString("Combo: " + engine.getCombo(), 20, barY + 5 + 48);

            // Tier label — coloured to match the milestone
            ComboTier tier = engine.getCurrentTier();
            if (tier != ComboTier.NONE) {
                Color tierColor = switch (tier) {
                    case HOT       -> new Color(255, 180,  60);
                    case FEVER     -> new Color(255, 120,  30);
                    case BLAZING   -> new Color(255,  60,  60);
                    case MAX_FEVER -> new Color(200,  60, 255);
                    default        -> Color.WHITE;
                };
                g2.setFont(new Font("Verdana", Font.BOLD, 16));
                g2.setColor(tierColor);
                g2.drawString(tier.label + "  " + tier.multiplier + "×", 20, barY + 5 + 70);
            }

            // Paused overlay text
            if (paused) {
                g2.setFont(PAUSE_FONT);
                g2.drawString("PAUSED", 320, 300);
            }

            // Countdown overlay
            if (countingDown && countdownValue > 0) {
                g2.setColor(new Color(0, 0, 0, 160));
                g2.fillRect(0, 0, LOGICAL_WIDTH, LOGICAL_HEIGHT);
                String num = String.valueOf(countdownValue);
                g2.setFont(COUNTDOWN_FONT);
                FontMetrics fm = g2.getFontMetrics();
                int cx = (LOGICAL_WIDTH  - fm.stringWidth(num)) / 2;
                int cy = (LOGICAL_HEIGHT + fm.getAscent() - fm.getDescent()) / 2;
                g2.setColor(new Color(0, 0, 0, 200));
                g2.drawString(num, cx + 4, cy + 4);
                g2.setColor(Color.WHITE);
                g2.drawString(num, cx, cy);
            }
        } finally {
            g2.dispose();
        }

        // Blit off-screen to real canvas
        g.drawImage(offscreen, 0, 0, null);
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    private Color laneColor(int lane) {
        return switch (lane) {
            case 0 -> Color.GREEN;
            case 1 -> Color.RED;
            case 2 -> Color.YELLOW;
            default -> Color.BLUE;
        };
    }

    /** Draw a filled or empty heart at (x, y) fitting inside a square of side `size`. */
    private void drawHeart(Graphics2D g2, int x, int y, int size, boolean filled) {
        Color fill   = filled ? new Color(220, 50, 50) : new Color(55, 55, 55);
        Color border = filled ? new Color(255, 100, 100) : new Color(90, 90, 90);
        int half = size / 2;
        int qtr  = size / 4;
        g2.setColor(fill);
        g2.fillOval(x,              y, half + 2, half + 2);
        g2.fillOval(x + half - 2,   y, half + 2, half + 2);
        int[] px = { x, x + size, x + half };
        int[] py = { y + qtr + 2, y + qtr + 2, y + size };
        g2.fillPolygon(px, py, 3);
        g2.setColor(border);
        g2.setStroke(new BasicStroke(1f));
        g2.drawOval(x,              y, half + 2, half + 2);
        g2.drawOval(x + half - 2,   y, half + 2, half + 2);
        g2.drawPolygon(px, py, 3);
    }
}