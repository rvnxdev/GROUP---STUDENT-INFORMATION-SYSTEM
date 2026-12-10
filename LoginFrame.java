import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;

public class LoginFrame extends JFrame {

    private static final Color NAVY = new Color(0x131F3B);
    private static final Color BLUE = new Color(0x2E62E0);
    private static final Color TEAL = new Color(0x14B8A6);
    private static final Color FIELD = new Color(0xF4F7FC);
    private static final Color FIELD_BORDER = new Color(0xC8D3E6);

    private final JTextField txtUser = new JTextField(20);
    private final JPasswordField txtPass = new JPasswordField(20);
    private final JCheckBox showPassword = new JCheckBox("Show password");
    private final JLabel errorLabel = new JLabel(" ");
    private final JButton signInButton = new JButton("Sign in to Dashboard");
    private char passwordEcho;
    private final EntrancePanel animatedShell = new EntrancePanel();

    public LoginFrame() {
        super("DEIHS School Asset Borrowing — Sign In");

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1024, 640);
        setMinimumSize(new Dimension(880, 540));
        setLocationRelativeTo(null);

        BackgroundPanel background = new BackgroundPanel();
        background.setLayout(new GridBagLayout());
        setContentPane(background);

        JPanel shell = new JPanel(new GridBagLayout());
        shell.setOpaque(false);
        shell.setBorder(new EmptyBorder(34, 42, 34, 42));

        JPanel left = buildIntro();
        JPanel right = buildCard();

        GridBagConstraints l = new GridBagConstraints();
        l.gridx = 0;
        l.gridy = 0;
        l.weightx = 1.0;
        l.weighty = 1.0;
        l.fill = GridBagConstraints.BOTH;
        l.insets = new Insets(0, 0, 0, 48);
        shell.add(left, l);

        GridBagConstraints r = new GridBagConstraints();
        r.gridx = 1;
        r.gridy = 0;
        r.weightx = 0;
        r.weighty = 1.0;
        r.anchor = GridBagConstraints.CENTER;
        r.fill = GridBagConstraints.VERTICAL;
        shell.add(right, r);

        animatedShell.setLayout(new BorderLayout());
        animatedShell.setOpaque(false);
        animatedShell.setBorder(new EmptyBorder(0, 0, 0, 0));
        animatedShell.add(shell, BorderLayout.CENTER);

        GridBagConstraints center = new GridBagConstraints();
        center.gridx = 0;
        center.gridy = 0;
        center.weightx = 1;
        center.weighty = 1;
        center.fill = GridBagConstraints.BOTH;
        background.add(animatedShell, center);

        txtUser.addActionListener(e -> attemptLogin());
        txtPass.addActionListener(e -> attemptLogin());
        signInButton.addActionListener(e -> attemptLogin());
        getRootPane().setDefaultButton(signInButton);

        SwingUtilities.invokeLater(() -> {
            setExtendedState(JFrame.MAXIMIZED_BOTH);
            txtUser.requestFocusInWindow();
            animatedShell.playEntrance();
        });
    }

    private static javax.swing.Icon loadSchoolLogo(int size) {
        File logoFile = new File("assets/school_logo.png");
        if (logoFile.isFile()) {
            try {
                BufferedImage image = ImageIO.read(logoFile);
                if (image != null) {
                    Image scaled = image.getScaledInstance(size, size, Image.SCALE_SMOOTH);
                    return new ImageIcon(scaled);
                }
            } catch (IOException ignored) {
                // Use the existing project logo if the supplied image cannot be loaded.
            }
        }
        return DB.loadLogo(96);
    }

    private JPanel buildIntro() {
        JPanel intro = new JPanel();
        intro.setOpaque(false);
        intro.setLayout(new BoxLayout(intro, BoxLayout.Y_AXIS));

        JLabel logo = new JLabel(loadSchoolLogo(96));
        logo.setAlignmentX(Component.LEFT_ALIGNMENT);
        logo.setBorder(new EmptyBorder(0, 0, 20, 0));
        intro.add(logo);

        JLabel school = new JLabel("DASMARIÑAS EAST INTEGRATED HIGH SCHOOL");
        school.setFont(new Font("SansSerif", Font.BOLD, 13));
        school.setForeground(new Color(226, 235, 250));
        school.setAlignmentX(Component.LEFT_ALIGNMENT);
        intro.add(school);

        JLabel title = new JLabel(
                "<html><div style='width:420px'>School Asset<br>Borrowing System</div></html>");
        title.setFont(new Font("SansSerif", Font.BOLD, 39));
        title.setForeground(Color.WHITE);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        title.setBorder(new EmptyBorder(13, 0, 12, 0));
        intro.add(title);

        JLabel subtitle = new JLabel(
                "<html><div style='width:420px'>A smarter property desk for tracking school assets, managing custody, and recording returns.</div></html>");
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 15));
        subtitle.setForeground(new Color(218, 228, 246));
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        subtitle.setMaximumSize(new Dimension(420, 58));
        subtitle.setPreferredSize(new Dimension(420, 48));
        subtitle.setBorder(new EmptyBorder(0, 0, 18, 0));
        intro.add(subtitle);

        intro.add(featurePill("01", "Live stock counts backed by MySQL transactions"));
        intro.add(Box.createVerticalStrut(9));
        intro.add(featurePill("02", "Printable custody slips and shift handover summaries"));
        intro.add(Box.createVerticalStrut(9));
        intro.add(featurePill("03", "Full and partial returns with append-only stock logs"));

        return intro;
    }

    private JComponent featurePill(String number, String message) {
        JPanel pill = new JPanel(new BorderLayout(13, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(16, 27, 52, 190));
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 15, 15);
                g2.setColor(new Color(255, 255, 255, 35));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 15, 15);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        pill.setOpaque(false);
        pill.setBorder(new EmptyBorder(12, 14, 12, 14));
        pill.setMaximumSize(new Dimension(460, 54));
        pill.setPreferredSize(new Dimension(460, 54));
        pill.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel num = new JLabel(number);
        num.setFont(new Font("SansSerif", Font.BOLD, 13));
        num.setForeground(new Color(128, 180, 255));
        num.setPreferredSize(new Dimension(28, 22));

        JLabel text = new JLabel("<html><div style='width:365px'>" + message + "</div></html>");
        text.setFont(new Font("SansSerif", Font.PLAIN, 13));
        text.setForeground(new Color(241, 245, 252));
        pill.add(num, BorderLayout.WEST);
        pill.add(text, BorderLayout.CENTER);
        return pill;
    }

    private JPanel buildCard() {
        JPanel card = new CardSurface();
        card.setLayout(new BorderLayout());
        card.setPreferredSize(new Dimension(390, 474));
        card.setMinimumSize(new Dimension(370, 450));
        card.setBorder(new EmptyBorder(36, 34, 25, 34));

        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        JLabel eyebrow = new JLabel("PROPERTY DESK");
        eyebrow.setFont(new Font("SansSerif", Font.BOLD, 11));
        eyebrow.setForeground(BLUE);
        eyebrow.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(eyebrow);

        JLabel heading = new JLabel("Custodian Sign In");
        heading.setFont(new Font("SansSerif", Font.BOLD, 26));
        heading.setForeground(new Color(0x18243B));
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        heading.setBorder(new EmptyBorder(9, 0, 25, 0));
        form.add(heading);

        form.add(fieldLabel("Username"));
        styleField(txtUser);
        form.add(txtUser);

        JLabel passLabel = fieldLabel("Password");
        passLabel.setBorder(new EmptyBorder(17, 0, 8, 0));
        form.add(passLabel);
        styleField(txtPass);
        passwordEcho = txtPass.getEchoChar();
        form.add(txtPass);

        showPassword.setOpaque(false);
        showPassword.setFont(new Font("SansSerif", Font.PLAIN, 12));
        showPassword.setForeground(new Color(0x65718A));
        showPassword.setFocusPainted(false);
        showPassword.setAlignmentX(Component.LEFT_ALIGNMENT);
        showPassword.setBorder(new EmptyBorder(10, 0, 1, 0));
        showPassword.addActionListener(e ->
                txtPass.setEchoChar(showPassword.isSelected() ? (char) 0 : passwordEcho));
        form.add(showPassword);

        errorLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        errorLabel.setForeground(new Color(0xC62828));
        errorLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        errorLabel.setBorder(new EmptyBorder(8, 0, 5, 0));
        form.add(errorLabel);

        signInButton.setFont(new Font("SansSerif", Font.BOLD, 14));
        signInButton.setForeground(Color.WHITE);
        signInButton.setBackground(BLUE);
        signInButton.setOpaque(false);
        signInButton.setContentAreaFilled(false);
        signInButton.setBorderPainted(false);
        signInButton.setFocusPainted(false);
        signInButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        signInButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        signInButton.setPreferredSize(new Dimension(320, 48));
        signInButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
        signInButton.setBorder(new EmptyBorder(0, 12, 2, 12));
        signInButton.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) {
                signInButton.putClientProperty("hover", Boolean.TRUE);
                signInButton.repaint();
            }
            @Override public void mouseExited(MouseEvent e) {
                signInButton.putClientProperty("hover", Boolean.FALSE);
                signInButton.repaint();
            }
        });
        signInButton.setUI(new javax.swing.plaf.basic.BasicButtonUI() {
            @Override
            public void paint(Graphics g, JComponent c) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = c.getWidth();
                int h = c.getHeight();
                boolean hover = Boolean.TRUE.equals(signInButton.getClientProperty("hover"));
                Color base = hover ? new Color(0x2250C4) : BLUE;
                g2.setColor(new Color(18, 39, 91, 75));
                g2.fillRoundRect(1, 4, w - 2, h - 2, 13, 13);
                g2.setPaint(new GradientPaint(0, 0, base.brighter(), 0, h, base));
                g2.fillRoundRect(0, 0, w - 2, h - 5, 13, 13);
                g2.setColor(new Color(255, 255, 255, 85));
                g2.drawLine(13, 2, w - 15, 2);
                g2.setColor(new Color(15, 42, 112, 150));
                g2.fillRoundRect(0, h - 7, w - 2, 5, 8, 8);
                g2.dispose();
                super.paint(g, c);
            }
        });
        form.add(signInButton);

        card.add(form, BorderLayout.CENTER);

        JLabel footer = new JLabel(
                "<html><div style='text-align:center'>Database: deihs_lab_inventory • Single counter account</div></html>",
                SwingConstants.CENTER);
        footer.setFont(new Font("SansSerif", Font.PLAIN, 10));
        footer.setForeground(new Color(0x77839A));
        footer.setBorder(new EmptyBorder(20, 0, 0, 0));
        card.add(footer, BorderLayout.SOUTH);

        LiftPanel liftedCard = new LiftPanel();
        liftedCard.setCard(card);
        return liftedCard;
    }

    private JLabel fieldLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("SansSerif", Font.BOLD, 12));
        label.setForeground(new Color(0x354158));
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        label.setBorder(new EmptyBorder(0, 0, 8, 0));
        return label;
    }

    private void styleField(JTextField field) {
        field.setFont(new Font("SansSerif", Font.PLAIN, 14));
        field.setForeground(new Color(0x202B40));
        field.setCaretColor(BLUE);
        field.setBackground(FIELD);
        field.setOpaque(true);
        field.setPreferredSize(new Dimension(320, 44));
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        field.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(FIELD_BORDER, 1, true),
                new EmptyBorder(0, 12, 0, 12)));
        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) {
                field.setBorder(BorderFactory.createCompoundBorder(
                        new LineBorder(BLUE, 1, true),
                        new EmptyBorder(0, 12, 0, 12)));
            }
            @Override public void focusLost(FocusEvent e) {
                field.setBorder(BorderFactory.createCompoundBorder(
                        new LineBorder(FIELD_BORDER, 1, true),
                        new EmptyBorder(0, 12, 0, 12)));
            }
        });
    }

    private void attemptLogin() {
        String user = txtUser.getText().trim();
        String pass = new String(txtPass.getPassword());

        if ("custodian".equalsIgnoreCase(user) && "deihs2026".equals(pass)) {
            new DashboardFrame("Custodian").setVisible(true);
            dispose();
        } else {
            errorLabel.setText("Invalid username or password. Please try again.");
            txtPass.setText("");
            txtPass.requestFocusInWindow();
        }
    }

    private static class CardSurface extends JPanel {
        CardSurface() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setPaint(new GradientPaint(0, 0, Color.WHITE, 0, getHeight(),
                    new Color(0xEEF3FB)));
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 24, 24);

            // Four-pixel blue-to-teal accent at the top edge.
            g2.setPaint(new GradientPaint(0, 0, BLUE, getWidth(), 0, TEAL));
            g2.fillRoundRect(0, 0, getWidth() - 1, 9, 24, 24);
            g2.setColor(new Color(255, 255, 255, 180));
            g2.fillRect(0, 5, getWidth() - 1, 4);
            g2.dispose();
            super.paintComponent(g);
        }

        @Override
        protected void paintBorder(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(0xD6DCE8));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 24, 24);
            g2.dispose();
        }
    }

    private static class LiftPanel extends JPanel {
        LiftPanel() {
            setOpaque(false);
            setLayout(null);
            setPreferredSize(new Dimension(398, 484));
            setMinimumSize(new Dimension(380, 460));
        }

        void setCard(JPanel cardPanel) {
            add(cardPanel);
            revalidate();
        }

        @Override
        public void doLayout() {
            if (getComponentCount() > 0) {
                Component c = getComponent(0);
                c.setBounds(0, 0, 390, 474);
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(7, 12, 26, 130));
            g2.fillRoundRect(8, 10, 390, 474, 25, 25);
            g2.setColor(new Color(255, 255, 255, 42));
            g2.drawRoundRect(8, 10, 390, 474, 25, 25);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static class EntrancePanel extends JPanel {
        private float progress = 0f;
        private Timer entranceTimer;

        void playEntrance() {
            if (entranceTimer != null && entranceTimer.isRunning()) {
                entranceTimer.stop();
            }
            final long start = System.nanoTime();
            entranceTimer = new Timer(16, e -> {
                float elapsed = (System.nanoTime() - start) / 1_000_000f;
                progress = Math.min(1f, elapsed / 850f);
                repaint();
                if (progress >= 1f) {
                    ((Timer) e.getSource()).stop();
                }
            });
            entranceTimer.start();
        }

        @Override
        protected void paintChildren(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            float eased = 1f - (float) Math.pow(1f - progress, 3);
            int lift = (int) ((1f - eased) * 18);
            g2.translate(0, lift);
            g2.setComposite(AlphaComposite.SrcOver.derive(Math.max(0.15f, eased)));
            super.paintChildren(g2);
            g2.dispose();
        }
    }

    private static class BackgroundPanel extends JPanel {
        private BufferedImage campus;

        BackgroundPanel() {
            setBackground(NAVY);
            try {
                File image = new File("assets/school_bg.jpg");
                if (image.isFile()) campus = ImageIO.read(image);
            } catch (Exception ignored) {
                campus = null;
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            int w = getWidth();
            int h = getHeight();

            if (campus != null) {
                double scale = Math.max((double) w / campus.getWidth(),
                                        (double) h / campus.getHeight());
                int dw = (int) Math.ceil(campus.getWidth() * scale);
                int dh = (int) Math.ceil(campus.getHeight() * scale);
                g2.drawImage(campus, (w - dw) / 2, (h - dh) / 2, dw, dh, this);
            } else {
                g2.setColor(NAVY);
                g2.fillRect(0, 0, w, h);
            }

            // Directional scrim: stronger over the text, lighter toward the campus/card side.
            g2.setPaint(new GradientPaint(0, 0, new Color(12, 21, 42, 195),
                    w, 0, new Color(12, 21, 42, 95)));
            g2.fillRect(0, 0, w, h);

            // Restrained animated-looking light streaks are static accents; no perpetual timer.
            g2.setPaint(new GradientPaint(0, h - 90, new Color(20, 184, 166, 0),
                    w, h - 90, new Color(20, 184, 166, 28)));
            g2.fillRect(0, h - 92, w, 2);
            g2.dispose();
        }

    }

    public static void main(String[] args) {
        DB.setupLookAndFeel();
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }
}
