import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.print.PrinterException;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

/**
 * DEIHS Laboratory Inventory - main dashboard.
 * Plain Swing + JDBC (MySQL). Default package. Uses DB.getConnection(), DB.esc(String),
 * DB.loadLogo(int) from the existing DB.java.
 */
public class DashboardFrame extends JFrame {

    // ------------------------------------------------------------------ constants
    static final Color NAVY = new Color(0x3A, 0x24, 0x2B);
    static final Color WORK = new Color(0xFB, 0xF0, 0xE8);
    static final Color CRATE_FRAME = new Color(0x5A, 0x35, 0x3B);
    static final Color ACCENT = new Color(0xD9, 0x82, 0x68);
    static final Color INK = new Color(0x3D, 0x2A, 0x2B);
    static final Color MUTED = new Color(0x8B, 0x70, 0x6A);
    static final Color LINE = new Color(0xE8, 0xC9, 0xB9);
    static final Color GREEN = new Color(0x5E, 0x9A, 0x78);
    static final Color AMBER = new Color(0xD9, 0x9A, 0x48);
    static final Color RED = new Color(0xC9, 0x5D, 0x5D);
    static final Color PEACH = new Color(0xF2, 0xB8, 0x9F);
    static final Color CREAM = new Color(0xFF, 0xF8, 0xF1);

    static final int SIDEBAR_W = 240;
    static final int DRAWER_W = 520;

    private static final String[] BRANCH_TITLES = {
            "Property and stock registry",
            "Asset, issuance and supply requisition",
            "Equipment turnover",
            "Property reports and Excel export"
    };

    /** Outstanding loan lines. Columns: 0 loan_id, 1 receipt_no, 2 borrower_name, 3 item_code, 4 item_name,
     *  5 out_qty, 6 due_date, 7 days_late, 8 loan_item_id, 9 item_id */
    private static final String OUTSTANDING_SQL =
            "SELECT l.loan_id, l.receipt_no, l.borrower_name, i.item_code, i.item_name, "
                    + "(li.qty_borrowed - li.qty_returned) AS out_qty, l.due_date, "
                    + "DATEDIFF(CURDATE(), l.due_date) AS days_late, li.loan_item_id, i.item_id "
                    + "FROM loans l JOIN loan_items li ON li.loan_id = l.loan_id "
                    + "JOIN items i ON i.item_id = li.item_id "
                    + "WHERE li.qty_borrowed > li.qty_returned ORDER BY l.due_date, l.loan_id";

    // ------------------------------------------------------------------ state
    private final String signedInUser;
    private final RoundedButton[] branchButtons = new RoundedButton[4];
    private final DrawerHost[] hosts = new DrawerHost[4];
    private int activeBranch = -1;

    private KpiCard kAvail, kLoan, kLow, kOver;
    private DefaultTableModel attentionModel, historyModel;
    private final List<Integer> attentionLoanIds = new ArrayList<>();
    private JLabel dateLabel;

    // ------------------------------------------------------------------ construction
    public DashboardFrame(String signedInUser) {
        super("DEIHS Laboratory Inventory - Dashboard");
        this.signedInUser = signedInUser == null ? "" : signedInUser;

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1440, 900);
        setMinimumSize(new Dimension(1120, 720));
        setResizable(true);
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(WORK);
        root.add(buildSidebar(), BorderLayout.WEST);
        root.add(buildWorkspace(), BorderLayout.CENTER);
        setContentPane(root);

        // drawers (one reusable dialog per branch)
        hosts[0] = new DrawerHost(BRANCH_TITLES[0], new RosterDrawer(0, BRANCH_TITLES[0]));
        hosts[1] = new DrawerHost(BRANCH_TITLES[1], new ReleaseDrawer(1, BRANCH_TITLES[1]));
        hosts[2] = new DrawerHost(BRANCH_TITLES[2], new LedgerDrawer(2, BRANCH_TITLES[2]));
        hosts[3] = new DrawerHost(BRANCH_TITLES[3], new ReceiptDrawer(3, BRANCH_TITLES[3]));

        addComponentListener(new ComponentAdapter() {
            @Override public void componentMoved(ComponentEvent e) { redock(); }
            @Override public void componentResized(ComponentEvent e) { redock(); }
        });

        SwingUtilities.invokeLater(this::refreshOverview);
    }

    // ------------------------------------------------------------------ sidebar
    private JPanel buildSidebar() {
        JPanel side = new JPanel(new BorderLayout());
        side.setBackground(NAVY);
        side.setPreferredSize(new Dimension(SIDEBAR_W, 10));
        side.setBorder(new EmptyBorder(18, 20, 18, 20));

        // top: logo
        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        JLabel logo = new JLabel();
        logo.setAlignmentX(Component.CENTER_ALIGNMENT);
        // Load the school's supplied logo first so an old database logo cannot override it.
        BufferedImage schoolLogo = loadAssetImage("school_logo.png");
        if (schoolLogo != null) {
            logo.setIcon(new ImageIcon(schoolLogo.getScaledInstance(82, 82, Image.SCALE_SMOOTH)));
        } else {
            // Keep the existing database logo as a fallback if the asset is not installed.
            try {
                Object o = DB.loadLogo(82);
                if (o instanceof Icon) {
                    logo.setIcon((Icon) o);
                } else if (o instanceof Image) {
                    logo.setIcon(new ImageIcon((Image) o));
                }
            } catch (Exception ignored) { }
        }
        if (logo.getIcon() == null) {
            logo.setText("DEIHS");
            logo.setForeground(Color.WHITE);
            logo.setFont(new Font("SansSerif", Font.BOLD, 22));
        }
        JLabel appName = new JLabel("LAB INVENTORY");
        appName.setForeground(new Color(0xA9B6D6));
        appName.setFont(new Font("SansSerif", Font.BOLD, 11));
        appName.setAlignmentX(Component.CENTER_ALIGNMENT);
        top.add(logo);
        top.add(Box.createVerticalStrut(6));
        top.add(appName);
        top.add(Box.createVerticalStrut(18));
        side.add(top, BorderLayout.NORTH);

        // middle: 4 wrapped toggle buttons
        JPanel mid = new JPanel();
        mid.setOpaque(false);
        mid.setLayout(new BoxLayout(mid, BoxLayout.Y_AXIS));
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            RoundedButton b = new RoundedButton(
                    "<html><div style='width:138px'>" + (i + 1) + "&nbsp;&nbsp;" + BRANCH_TITLES[i] + "</div></html>",
                    CRATE_FRAME, 16);
            b.setHorizontalAlignment(SwingConstants.LEFT);
            b.setMargin(new Insets(4, 14, 4, 8));
            b.setFont(new Font("SansSerif", Font.BOLD, 12));
            b.setAlignmentX(Component.LEFT_ALIGNMENT);
            Dimension d = new Dimension(200, 56);
            b.setPreferredSize(d);
            b.setMinimumSize(d);
            b.setMaximumSize(d);
            b.addActionListener(e -> toggleBranch(idx));
            branchButtons[i] = b;
            mid.add(b);
            mid.add(Box.createVerticalStrut(10));
        }
        side.add(mid, BorderLayout.CENTER);

        // bottom: crate preview + signed-in user
        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        CratePreviewBox crates = new CratePreviewBox();
        crates.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel who = new JLabel("SIGN IN AS: " + signedInUser);
        who.setForeground(new Color(0xC9D3EC));
        who.setFont(new Font("SansSerif", Font.BOLD, 11));
        who.setAlignmentX(Component.LEFT_ALIGNMENT);
        bottom.add(crates);
        bottom.add(Box.createVerticalStrut(10));
        bottom.add(who);
        side.add(bottom, BorderLayout.SOUTH);
        return side;
    }

    // ------------------------------------------------------------------ workspace (overview)
    private JPanel buildWorkspace() {
        JPanel ws = new JPanel(new BorderLayout());
        ws.setBackground(WORK);
        ws.add(buildHeaderStrip(), BorderLayout.NORTH);

        JPanel body = new BackdropPanel(new BorderLayout(0, 14));
        body.setOpaque(false);
        body.setBorder(new EmptyBorder(18, 20, 18, 20));

        JPanel kpis = new JPanel(new GridLayout(1, 4, 12, 0));
        kpis.setOpaque(false);
        kpis.setPreferredSize(new Dimension(10, 92));
        kAvail = new KpiCard("Available", GREEN);
        kLoan = new KpiCard("On Loan", ACCENT);
        kLow = new KpiCard("Low Stock", AMBER);
        kOver = new KpiCard("Overdue", RED);
        kpis.add(kAvail);
        kpis.add(kLoan);
        kpis.add(kLow);
        kpis.add(kOver);
        body.add(kpis, BorderLayout.NORTH);

        JPanel lists = new JPanel(new GridLayout(2, 1, 0, 12));
        lists.setOpaque(false);

        attentionModel = model("Type", "Item / Borrower", "Detail");
        JTable attention = styledTable(attentionModel);
        attention.getColumnModel().getColumn(0).setPreferredWidth(90);
        attention.getColumnModel().getColumn(1).setPreferredWidth(260);
        attention.getColumnModel().getColumn(2).setPreferredWidth(300);
        attention.getColumnModel().getColumn(0).setCellRenderer(new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
                Component comp = super.getTableCellRendererComponent(t, v, sel, foc, r, c);
                String s = String.valueOf(v);
                if (!sel) {
                    comp.setBackground("OVERDUE".equals(s) ? new Color(0xFE,0xE2,0xE2) : new Color(0xFE,0xF3,0xC7));
                    comp.setForeground("OVERDUE".equals(s) ? new Color(0xB9,0x1C,0x1C) : new Color(0x92,0x40,0x0E));
                }
                comp.setFont(comp.getFont().deriveFont(Font.BOLD));
                ((JLabel) comp).setHorizontalAlignment(SwingConstants.CENTER);
                return comp;
            }
        });
        attention.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int row = attention.rowAtPoint(e.getPoint());
                    if (row >= 0 && row < attentionLoanIds.size() && attentionLoanIds.get(row) > 0) {
                        openReceiptForLoan(attentionLoanIds.get(row));
                    }
                }
            }
        });
        lists.add(listCard("Needs Attention", "double-click an overdue row to open its receipt", attention));

        historyModel = model("When", "Item", "Action", "Qty", "Ref no");
        JTable history = styledTable(historyModel);
        history.getColumnModel().getColumn(0).setPreferredWidth(110);
        history.getColumnModel().getColumn(1).setPreferredWidth(240);
        history.getColumnModel().getColumn(2).setPreferredWidth(90);
        history.getColumnModel().getColumn(3).setPreferredWidth(50);
        history.getColumnModel().getColumn(4).setPreferredWidth(140);
        lists.add(listCard("Recent History (Audit Logs)", "latest stock movements", history));

        body.add(lists, BorderLayout.CENTER);
        ws.add(body, BorderLayout.CENTER);
        return ws;
    }

    private JPanel listCard(String title, String hint, JTable table) {
        SectionCard card = new SectionCard();
        JPanel head = new JPanel(new BorderLayout());
        head.setBackground(new Color(0xF3, 0xF6, 0xFC));
        head.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0xD3, 0xDC, 0xEA)),
                new EmptyBorder(10, 16, 8, 16)));
        JLabel t = new JLabel(title);
        t.setFont(new Font("SansSerif", Font.BOLD, 14));
        t.setForeground(INK);
        JLabel h = new JLabel(hint);
        h.setFont(new Font("SansSerif", Font.PLAIN, 11));
        h.setForeground(MUTED);
        head.add(t, BorderLayout.WEST);
        head.add(h, BorderLayout.EAST);
        card.add(head, BorderLayout.NORTH);
        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(new EmptyBorder(0, 10, 10, 10));
        sp.getViewport().setBackground(Color.WHITE);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(true);
        card.add(sp, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildHeaderStrip() {
        HeaderStrip strip = new HeaderStrip();
        strip.setLayout(new BorderLayout());
        strip.setPreferredSize(new Dimension(10, 136));
        strip.setBorder(new EmptyBorder(14, 20, 14, 20));

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("DASHBOARD");
        title.setForeground(Color.WHITE);
        title.setFont(new Font("SansSerif", Font.BOLD, 28));
        dateLabel = new JLabel(todayText());
        dateLabel.setForeground(new Color(0xD5DDF2));
        dateLabel.setFont(new Font("SansSerif", Font.PLAIN, 13));
        left.add(Box.createVerticalGlue());
        left.add(title);
        left.add(Box.createVerticalStrut(2));
        left.add(dateLabel);
        left.add(Box.createVerticalGlue());
        strip.add(left, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        right.setOpaque(false);
        RoundedButton quick = new RoundedButton("＋  Quick Borrow", ACCENT, 16);
        quick.setFont(new Font("SansSerif", Font.BOLD, 12));
        quick.setPreferredSize(new Dimension(154, 44));
        quick.addActionListener(e -> showBranch(1));
        RoundedButton handover = new RoundedButton("⇧  Shift Handover", new Color(0x8A, 0x5B, 0x58), 16);
        handover.setFont(new Font("SansSerif", Font.BOLD, 12));
        handover.setPreferredSize(new Dimension(166, 44));
        handover.addActionListener(e -> printHandover());
        right.add(quick);
        right.add(handover);
        JPanel rightWrap = new JPanel(new GridBagLayout());
        rightWrap.setOpaque(false);
        rightWrap.add(right);
        strip.add(rightWrap, BorderLayout.EAST);
        return strip;
    }

    /** Loads an image from the classpath assets folder or the project's ./assets folder. */
    private static BufferedImage loadAssetImage(String filename) {
        String resource = "/assets/" + filename;
        try {
            java.net.URL url = DashboardFrame.class.getResource(resource);
            if (url != null) return ImageIO.read(url);
        } catch (Exception ignored) { }
        try {
            File file = new File("assets", filename);
            if (file.isFile()) return ImageIO.read(file);
        } catch (Exception ignored) { }
        return null;
    }

    private static String todayText() {
        return LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy"));
    }

    // ------------------------------------------------------------------ public API
    /** Re-queries the overview (KPI tiles, Needs Attention, Recent History) and animates the KPI numbers. */
    public void refreshOverview() {
        try {
            dateLabel.setText(todayText());

            int avail = scalar("SELECT COALESCE(SUM(available_qty),0) FROM items");
            int onLoan = scalar("SELECT COALESCE(SUM(qty_borrowed - qty_returned),0) FROM loan_items WHERE qty_borrowed > qty_returned");
            int low = scalar("SELECT COUNT(*) FROM items WHERE available_qty <= reorder_level");
            int over = scalar("SELECT COUNT(DISTINCT l.loan_id) FROM loans l JOIN loan_items li ON li.loan_id = l.loan_id "
                    + "WHERE li.qty_borrowed > li.qty_returned AND l.due_date < CURDATE()");

            attentionModel.setRowCount(0);
            attentionLoanIds.clear();
            Result lowRows = run("SELECT item_code, item_name, available_qty, reorder_level FROM items "
                    + "WHERE available_qty <= reorder_level ORDER BY available_qty, item_name LIMIT 50");
            for (Object[] r : lowRows.rows) {
                attentionModel.addRow(new Object[]{"LOW STOCK", str(r[0]) + " - " + str(r[1]),
                        num(r[2]) + " left (reorder at " + num(r[3]) + ")"});
                attentionLoanIds.add(-1);
            }
            Result overRows = run("SELECT l.loan_id, l.receipt_no, l.borrower_name, l.due_date, "
                    + "SUM(li.qty_borrowed - li.qty_returned) AS out_qty, DATEDIFF(CURDATE(), l.due_date) AS days_late "
                    + "FROM loans l JOIN loan_items li ON li.loan_id = l.loan_id "
                    + "WHERE li.qty_borrowed > li.qty_returned AND l.due_date < CURDATE() "
                    + "GROUP BY l.loan_id, l.receipt_no, l.borrower_name, l.due_date ORDER BY l.due_date LIMIT 50");
            for (Object[] r : overRows.rows) {
                attentionModel.addRow(new Object[]{"OVERDUE", str(r[2]) + " (" + str(r[1]) + ")",
                        num(r[4]) + " pc(s) out - due " + fmt(r[3]) + ", " + num(r[5]) + " day(s) late"});
                attentionLoanIds.add(num(r[0]));
            }

            historyModel.setRowCount(0);
            Result hist = run("SELECT s.created_at, i.item_code, i.item_name, s.action, s.qty_change, s.ref_no "
                    + "FROM stock_logs s LEFT JOIN items i ON i.item_id = s.item_id "
                    + "ORDER BY s.created_at DESC, s.log_id DESC LIMIT 25");
            for (Object[] r : hist.rows) {
                int q = num(r[4]);
                historyModel.addRow(new Object[]{fmt(r[0]),
                        (r[1] == null ? "" : str(r[1]) + " - ") + str(r[2]), str(r[3]),
                        (q > 0 ? "+" : "") + q, str(r[5])});
            }

            kAvail.animateTo(avail);
            kLoan.animateTo(onLoan);
            kLow.animateTo(low);
            kOver.animateTo(over);
        } catch (RuntimeException ex) {
            fail(ex);
        }
    }

    /** Opens the Receipt drawer (branch 4) and selects the receipt of the given loan. */
    public void openReceiptForLoan(int loanId) {
        showBranch(3);
        ((ReceiptDrawer) hosts[3].content).selectLoan(loanId);
    }

    // ------------------------------------------------------------------ drawer control
    private void toggleBranch(int idx) {
        for (int i = 0; i < hosts.length; i++) {
            if (i != idx && hosts[i] != null) hosts[i].hideNow();
        }
        if (hosts[idx].isOpen()) {
            hosts[idx].hideNow();
            activeBranch = -1;
        } else {
            hosts[idx].open();
            activeBranch = idx;
        }
        syncButtons();
    }

    private void showBranch(int idx) {
        for (int i = 0; i < hosts.length; i++) {
            if (i != idx) hosts[i].hideNow();
        }
        if (!hosts[idx].isOpen()) hosts[idx].open();
        activeBranch = idx;
        syncButtons();
    }

    private void hideBranch(int idx) {
        hosts[idx].hideNow();
        if (activeBranch == idx) activeBranch = -1;
        syncButtons();
    }

    private void syncButtons() {
        for (int i = 0; i < branchButtons.length; i++) {
            branchButtons[i].setActive(i == activeBranch);
        }
    }

    private void redock() {
        if (!isShowing()) return;
        Point p = getContentPane().getLocationOnScreen();
        for (DrawerHost h : hosts) {
            if (h != null && h.isOpen()) {
                h.dlg.setLocation(p.x + SIDEBAR_W, p.y);
            }
        }
    }

    /** One reusable undecorated, non-modal dialog per branch. */
    private class DrawerHost {
        final JDialog dlg;
        final Drawer content;
        Timer slide;

        DrawerHost(String title, Drawer d) {
            this.content = d;
            d.init();
            dlg = new JDialog(DashboardFrame.this, title, false);
            dlg.setUndecorated(true);
            dlg.getContentPane().setLayout(new BorderLayout());
            dlg.getContentPane().add(d, BorderLayout.CENTER);
        }

        boolean isOpen() { return dlg.isVisible(); }

        void hideNow() {
            if (slide != null) slide.stop();
            dlg.setVisible(false);
        }

        void open() {
            if (!DashboardFrame.this.isShowing()) return;
            if (slide != null) slide.stop();
            Container cp = getContentPane();
            Point p = cp.getLocationOnScreen();
            final int h = cp.getHeight();
            dlg.setSize(DRAWER_W, h);
            dlg.setLocation(p.x + SIDEBAR_W, p.y);

            final Container dc = dlg.getContentPane();
            dc.setLayout(null);
            content.setBounds(-DRAWER_W, 0, DRAWER_W, h);
            content.refreshData();
            dlg.setVisible(true);

            final int total = 11;
            final int[] tick = {0};
            slide = new Timer(15, null);
            slide.addActionListener(e -> {
                tick[0]++;
                double t = Math.min(1.0, tick[0] / (double) total);
                double ease = 1 - Math.pow(1 - t, 3);
                int x = (int) Math.round(-DRAWER_W + DRAWER_W * ease);
                if (tick[0] >= total) {
                    slide.stop();
                    content.setLocation(0, 0);
                    dc.setLayout(new BorderLayout());
                    dc.add(content, BorderLayout.CENTER);
                    dc.revalidate();
                    dc.repaint();
                } else {
                    content.setLocation(x, 0);
                }
            });
            slide.start();
        }
    }

    // ------------------------------------------------------------------ shift handover
    private void printHandover() {
        try {
            String html = handoverHtml();
            JEditorPane ed = new JEditorPane("text/html", html);
            ed.setEditable(false);
            ed.print();
        } catch (PrinterException ex) {
            JOptionPane.showMessageDialog(this, "Could not print: " + ex.getMessage(), "Shift Handover", JOptionPane.ERROR_MESSAGE);
        } catch (RuntimeException ex) {
            fail(ex);
        }
    }

    private String handoverHtml() {
        Result out = run(OUTSTANDING_SQL);
        Result low = run("SELECT item_code, item_name, office, available_qty, reorder_level FROM items "
                + "WHERE available_qty <= reorder_level ORDER BY available_qty, item_name");
        String stamp = new SimpleDateFormat("MMM d, yyyy HH:mm").format(new java.util.Date());

        StringBuilder sb = new StringBuilder();
        sb.append("<html><body style='font-family:sans-serif;font-size:11pt'>");
        sb.append("<h2>DEIHS Laboratory - Shift Handover</h2>");
        sb.append("<p>Prepared ").append(DB.esc(stamp)).append(" by ").append(DB.esc(signedInUser)).append("</p>");

        sb.append("<h3>Items On Loan</h3>");
        if (out.rows.isEmpty()) {
            sb.append("<p>None.</p>");
        } else {
            sb.append("<table border='1' cellspacing='0' cellpadding='4' width='100%'>");
            sb.append("<tr bgcolor='#DDE3F3'><th>Receipt</th><th>Borrower</th><th>Item</th><th>Qty out</th><th>Due</th></tr>");
            for (Object[] r : out.rows) {
                sb.append("<tr>").append(td(r[1])).append(td(r[2]))
                        .append(td(str(r[3]) + " - " + str(r[4]))).append(td(num(r[5])))
                        .append(td(fmt(r[6]))).append("</tr>");
            }
            sb.append("</table>");
        }

        sb.append("<h3>Overdue</h3>");
        boolean anyOver = false;
        StringBuilder ov = new StringBuilder();
        ov.append("<table border='1' cellspacing='0' cellpadding='4' width='100%'>");
        ov.append("<tr bgcolor='#F6D5D5'><th>Receipt</th><th>Borrower</th><th>Item</th><th>Qty out</th><th>Due</th><th>Days late</th></tr>");
        for (Object[] r : out.rows) {
            if (num(r[7]) > 0) {
                anyOver = true;
                ov.append("<tr>").append(td(r[1])).append(td(r[2]))
                        .append(td(str(r[3]) + " - " + str(r[4]))).append(td(num(r[5])))
                        .append(td(fmt(r[6]))).append(td(num(r[7]))).append("</tr>");
            }
        }
        ov.append("</table>");
        sb.append(anyOver ? ov.toString() : "<p>None.</p>");

        sb.append("<h3>Low Stock</h3>");
        if (low.rows.isEmpty()) {
            sb.append("<p>None.</p>");
        } else {
            sb.append("<table border='1' cellspacing='0' cellpadding='4' width='100%'>");
            sb.append("<tr bgcolor='#FBE9C2'><th>Code</th><th>Item</th><th>Office</th><th>Available</th><th>Reorder at</th></tr>");
            for (Object[] r : low.rows) {
                sb.append("<tr>").append(td(r[0])).append(td(r[1])).append(td(r[2]))
                        .append(td(num(r[3]))).append(td(num(r[4]))).append("</tr>");
            }
            sb.append("</table>");
        }
        sb.append("<p><br>Outgoing: ____________________ &nbsp;&nbsp; Incoming: ____________________</p>");
        sb.append("</body></html>");
        return sb.toString();
    }

    private static String td(Object o) {
        return "<td>" + DB.esc(str(o)) + "</td>";
    }

    // ------------------------------------------------------------------ DB helpers
    static final class Result {
        String[] cols = new String[0];
        final List<Object[]> rows = new ArrayList<>();
    }

    static Result run(String sql, Object... params) {
        Result r = new Result();
        try (Connection c = DB.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData md = rs.getMetaData();
                int n = md.getColumnCount();
                r.cols = new String[n];
                for (int i = 0; i < n; i++) r.cols[i] = md.getColumnLabel(i + 1);
                while (rs.next()) {
                    Object[] row = new Object[n];
                    for (int i = 0; i < n; i++) row[i] = rs.getObject(i + 1);
                    r.rows.add(row);
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
        return r;
    }

    static int scalar(String sql, Object... params) {
        Result r = run(sql, params);
        if (r.rows.isEmpty() || r.rows.get(0)[0] == null) return 0;
        return num(r.rows.get(0)[0]);
    }

    static void log(Connection c, int itemId, String action, int qty, String ref) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO stock_logs(item_id, action, qty_change, ref_no, created_at) VALUES(?,?,?,?,NOW())")) {
            ps.setInt(1, itemId);
            ps.setString(2, action);
            ps.setInt(3, qty);
            ps.setString(4, ref);
            ps.executeUpdate();
        }
    }

    static int num(Object o) { return o instanceof Number ? ((Number) o).intValue() : 0; }

    static String str(Object o) { return o == null ? "" : String.valueOf(o); }

    static String fmt(Object o) {
        if (o == null) return "";
        if (o instanceof Timestamp) return new SimpleDateFormat("MMM d, HH:mm").format((Timestamp) o);
        return o.toString();
    }

    private void fail(Exception ex) {
        JOptionPane.showMessageDialog(this, "Database error: " + ex.getMessage(), "DEIHS Inventory", JOptionPane.ERROR_MESSAGE);
    }

    private void warn(String msg) {
        JOptionPane.showMessageDialog(this, msg, "DEIHS Inventory", JOptionPane.WARNING_MESSAGE);
    }

    // ------------------------------------------------------------------ table helpers
    static DefaultTableModel model(String... cols) {
        return new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
    }

    static JTable styledTable(DefaultTableModel m) {
        JTable t = new JTable(m);
        t.setRowHeight(30);
        t.setShowGrid(false);
        t.setIntercellSpacing(new Dimension(0, 0));
        t.setFont(new Font("SansSerif", Font.PLAIN, 12));
        t.setForeground(INK);
        t.setBackground(Color.WHITE);
        t.setSelectionBackground(new Color(0xDCE8FF));
        t.setSelectionForeground(NAVY);
        t.setFillsViewportHeight(true);
        t.setGridColor(new Color(0xE6, 0xEC, 0xF5));
        t.setRowMargin(0);
        t.getTableHeader().setReorderingAllowed(false);
        t.getTableHeader().setPreferredSize(new Dimension(10, 30));
        t.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 11));
        t.getTableHeader().setBackground(new Color(0xEE, 0xF2, 0xFA));
        t.getTableHeader().setForeground(new Color(0x2D, 0x3A, 0x54));
        t.getTableHeader().setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0xD3, 0xDC, 0xEA)));
        DefaultTableCellRenderer base = new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                    boolean focus, int row, int column) {
                Component c = super.getTableCellRendererComponent(table, value, selected, focus, row, column);
                setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0xE6, 0xEC, 0xF5)));
                if (selected) { c.setBackground(new Color(0xDCE8FF)); c.setForeground(NAVY); }
                else { c.setBackground(Color.WHITE); c.setForeground(INK); }
                setFont(table.getFont());
                setHorizontalAlignment(SwingConstants.LEFT);
                return c;
            }
        };
        for (int col = 0; col < t.getColumnCount(); col++) t.getColumnModel().getColumn(col).setCellRenderer(base);
        // Overview-specific status/action/quantity tinting; drawers retain the clean base renderer.
        if (m.getColumnCount() == 3 && "Type".equals(String.valueOf(m.getColumnName(0)))) {
            t.getColumnModel().getColumn(0).setCellRenderer(new DefaultTableCellRenderer() {
                @Override public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                        boolean focus, int row, int column) {
                    JLabel c = (JLabel) base.getTableCellRendererComponent(table, value, selected, focus, row, column);
                    String status = String.valueOf(value);
                    if (!selected) {
                        if ("OVERDUE".equals(status)) { c.setOpaque(true); c.setBackground(new Color(0xFE,0xE2,0xE2)); c.setForeground(new Color(0xB9,0x1C,0x1C)); }
                        else if ("LOW STOCK".equals(status)) { c.setOpaque(true); c.setBackground(new Color(0xFE,0xF3,0xC7)); c.setForeground(new Color(0x92,0x40,0x0E)); }
                    }
                    c.setFont(c.getFont().deriveFont(Font.BOLD));
                    c.setHorizontalAlignment(SwingConstants.CENTER);
                    return c;
                }
            });
        }
        if (m.getColumnCount() == 5 && "When".equals(String.valueOf(m.getColumnName(0)))) {
            t.getColumnModel().getColumn(3).setCellRenderer(new DefaultTableCellRenderer() {
                @Override public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focus, int row, int column) {
                    JLabel c = (JLabel) base.getTableCellRendererComponent(table, value, selected, focus, row, column);
                    c.setHorizontalAlignment(SwingConstants.RIGHT); c.setFont(c.getFont().deriveFont(Font.BOLD)); return c;
                }
            });
            t.getColumnModel().getColumn(2).setCellRenderer(new DefaultTableCellRenderer() {
                @Override public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focus, int row, int column) {
                    JLabel c = (JLabel) base.getTableCellRendererComponent(table, value, selected, focus, row, column);
                    String a = String.valueOf(value).toUpperCase();
                    if (!selected) {
                        if (a.contains("RETURN")) c.setForeground(new Color(0x16,0x7A,0x52));
                        else if (a.contains("ISSUE") || a.contains("BORROW")) c.setForeground(new Color(0x2E,0x62,0xC8));
                        else if (a.contains("ADJUST")) c.setForeground(new Color(0x9A,0x63,0x0A));
                    }
                    c.setFont(c.getFont().deriveFont(Font.BOLD)); return c;
                }
            });
        }
        return t;
    }

    static void styleInput(JComponent c) {
        c.setFont(new Font("SansSerif", Font.PLAIN, 13));
        c.setForeground(INK);
        c.setBackground(new Color(0xFF, 0xFB, 0xF7));
        c.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xE3, 0xBD, 0xAA), 1, true),
                new EmptyBorder(7, 10, 7, 10)));
        if (c instanceof JTextField) ((JTextField)c).setCaretColor(ACCENT);
        if (c instanceof JComboBox) ((JComboBox<?>)c).setFocusable(true);
    }

    static JLabel small(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("SansSerif", Font.PLAIN, 12));
        l.setForeground(MUTED);
        return l;
    }

    static void addRow(JPanel p, int row, String label, JComponent comp) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0; g.gridy = row; g.anchor = GridBagConstraints.WEST;
        g.insets = new Insets(3, 0, 3, 8);
        p.add(small(label), g);
        g = new GridBagConstraints();
        g.gridx = 1; g.gridy = row; g.weightx = 1; g.fill = GridBagConstraints.HORIZONTAL;
        g.insets = new Insets(3, 0, 3, 0);
        p.add(comp, g);
    }

    static Color brighten(Color c, float f) {
        int r = Math.min(255, Math.round(c.getRed() + (255 - c.getRed()) * f));
        int g = Math.min(255, Math.round(c.getGreen() + (255 - c.getGreen()) * f));
        int b = Math.min(255, Math.round(c.getBlue() + (255 - c.getBlue()) * f));
        return new Color(r, g, b, c.getAlpha());
    }

    // ================================================================== reusable widgets
    static class RoundedPanel extends JPanel {
        protected final int arc;
        protected Color fill;
        protected int bottomPad;
        RoundedPanel(LayoutManager lm, Color fill, int arc) { super(lm); this.fill=fill; this.arc=arc; setOpaque(false); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2=(Graphics2D)g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w=getWidth()-1, h=getHeight()-1-bottomPad;
            g2.setColor(fill); g2.fillRoundRect(0,0,w,h,arc,arc);
            g2.setColor(LINE); g2.drawRoundRect(0,0,w,h,arc,arc);
            g2.dispose(); super.paintComponent(g);
        }
    }

    static class SectionCard extends RoundedPanel {
        SectionCard() { super(new BorderLayout(), CREAM, 18); setBorder(BorderFactory.createLineBorder(new Color(0xE6,0xC5,0xB5))); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2=(Graphics2D)g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(74,43,39,34)); g2.fillRoundRect(5,7,getWidth()-7,getHeight()-8,20,20);
            g2.setPaint(new GradientPaint(0,0,new Color(0xFF,0xFC,0xF8),0,getHeight(),new Color(0xF9,0xE9,0xDE))); g2.fillRoundRect(0,0,getWidth()-5,getHeight()-6,20,20);
            g2.setColor(new Color(0xE2,0xBE,0xAC)); g2.drawRoundRect(0,0,getWidth()-5,getHeight()-6,20,20);
            g2.dispose(); super.paintComponent(g);
        }
    }

    static class RoundedButton extends JButton {
        private Color base; private final int arc; private boolean hover; private boolean active;
        RoundedButton(String text, Color base, int arc) {
            this.base=base; this.arc=arc; setText(text); setContentAreaFilled(false); setBorderPainted(false);
            setFocusPainted(false); setOpaque(false); setForeground(Color.WHITE);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter(){
                @Override public void mouseEntered(MouseEvent e){hover=true;repaint();}
                @Override public void mouseExited(MouseEvent e){hover=false;repaint();}
            });
        }
        @Override public void updateUI(){setUI(new BasicButtonUI());}
        void setActive(boolean a){active=a;repaint();}
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2=(Graphics2D)g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            int w=getWidth(), h=getHeight();
            Color top, bottom;
            if (active) { top=new Color(0xF2,0xB8,0x9F); bottom=new Color(0xC9,0x76,0x5F); }
            else if (getParent()!=null && getParent().getParent() instanceof JPanel && getParent().getParent().getBackground().equals(NAVY)) {
                top=new Color(0x6B,0x43,0x45); bottom=new Color(0x3A,0x24,0x2B);
            } else { top=brighten(base, hover?0.20f:0.10f); bottom=base.darker(); }
            g2.setColor(new Color(0,0,0,35)); g2.fillRoundRect(2,3,w-3,h-3,arc,arc);
            g2.setPaint(new GradientPaint(0,0,top,0,h,bottom)); g2.fillRoundRect(0,0,w-2,h-2,arc,arc);
            g2.setColor(new Color(255,255,255,active?75:45)); g2.drawLine(arc/2,1,w-arc/2-3,1);
            g2.setColor(new Color(0,0,0,65)); g2.fillRoundRect(2,h-4,w-6,3,3,3);
            if(active){g2.setPaint(new GradientPaint(0,8,new Color(0x8B,0xE7,0xFF),0,h-8,new Color(0x43,0xB9,0xF2)));g2.fillRoundRect(0,7,4,Math.max(4,h-15),4,4);}
            g2.dispose(); super.paintComponent(g);
        }
    }

    /** Full-workspace school-photo backdrop with a warm translucent peach wash. */
    static class BackdropPanel extends JPanel {
        private BufferedImage bg;
        BackdropPanel(LayoutManager lm) {
            super(lm);
            setOpaque(false);
            bg = loadAssetImage("school_bg.png");
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            int w = getWidth(), h = getHeight();
            if (bg != null && w > 0 && h > 0) {
                double scale = Math.max(w / (double) bg.getWidth(), h / (double) bg.getHeight());
                int sw = (int) (w / scale), sh = (int) (h / scale);
                int sx = (bg.getWidth() - sw) / 2, sy = (bg.getHeight() - sh) / 2;
                g2.drawImage(bg, 0, 0, w, h, sx, sy, sx + sw, sy + sh, null);
            } else { g2.setColor(WORK); g2.fillRect(0, 0, w, h); }
            g2.setColor(new Color(255, 238, 226, 205));
            g2.fillRect(0, 0, w, h);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Overview header: cover-cropped school_bg.jpg.jpeg with a dark navy overlay. */
    static class HeaderStrip extends JPanel {
        private BufferedImage bg;

        HeaderStrip() {
            setOpaque(true);
            setBackground(NAVY);
            bg = loadAssetImage("school_bg.png");
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            int w = getWidth(), h = getHeight();
            g2.setColor(NAVY);
            g2.fillRect(0, 0, w, h);
            if (bg != null && w > 0 && h > 0) {
                int iw = bg.getWidth(), ih = bg.getHeight();
                double scale = Math.max(w / (double) iw, h / (double) ih);
                int sw = (int) Math.round(w / scale), sh = (int) Math.round(h / scale);
                int sx = (iw - sw) / 2, sy = (ih - sh) / 2;
                g2.drawImage(bg, 0, 0, w, h, sx, sy, sx + sw, sy + sh, null);
            }
            g2.setColor(new Color(65, 38, 42, 150));
            g2.fillRect(0, 0, w, h);
            g2.dispose();
        }
    }

    /** KPI tile: animated number (12 ticks / 18 ms, cubic ease-out) and 2px hover lift. */
    static class KpiCard extends RoundedPanel {
        private final JLabel value = new JLabel("0");
        private final Color accent;
        private Timer anim;
        private int shown = 0;
        private boolean hover;

        KpiCard(String caption, Color accent) {
            super(new BorderLayout(), Color.WHITE, 18);
            this.accent = accent;
            this.bottomPad = 3;
            setBorder(new EmptyBorder(12, 20, 15, 12));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            value.setFont(new Font("SansSerif", Font.BOLD, 32));
            value.setForeground(INK);
            JLabel cap = new JLabel(caption.toUpperCase());
            cap.setFont(new Font("SansSerif", Font.BOLD, 11));
            cap.setForeground(MUTED);
            add(cap, BorderLayout.NORTH);
            add(value, BorderLayout.CENTER);

            MouseAdapter hl = new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { setHover(true); }
                @Override public void mouseExited(MouseEvent e) {
                    Point p = SwingUtilities.convertPoint((Component) e.getSource(), e.getPoint(), KpiCard.this);
                    if (!KpiCard.this.contains(p)) setHover(false);
                }
            };
            addMouseListener(hl);
            value.addMouseListener(hl);
            cap.addMouseListener(hl);
        }

        private void setHover(boolean h) {
            if (hover != h) { hover = h; repaint(); }
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2=(Graphics2D)g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            int w=getWidth(), h=getHeight();
            g2.setColor(new Color(15,23,42,32)); g2.fillRoundRect(4,5,w-6,h-7,18,18);
            g2.setPaint(new GradientPaint(0,0,new Color(0xFF,0xFC,0xF8),0,h,new Color(0xF5,0xE2,0xD6)));
            g2.fillRoundRect(0,0,w-5,h-6,18,18);
            g2.setColor(new Color(0xE4,0xC4,0xB5)); g2.drawRoundRect(0,0,w-5,h-6,18,18);
            g2.setColor(new Color(255,255,255,180)); g2.drawLine(12,1,w-18,1);
            g2.setColor(new Color(0,0,0,22)); g2.drawLine(14,h-8,w-18,h-8);
            g2.setPaint(new GradientPaint(8,14,brighten(accent,0.18f),8,h-20,accent));
            g2.fillRoundRect(8,14,4,Math.max(8,h-34),4,4);
            g2.dispose();
            super.paintComponent(g);
        }

        void animateTo(int target) {
            if (anim != null) anim.stop();
            final int from = shown;
            final int ticks = 12;
            final int[] k = {0};
            anim = new Timer(18, null);
            anim.addActionListener(e -> {
                k[0]++;
                double t = Math.min(1.0, k[0] / (double) ticks);
                double ease = 1 - Math.pow(1 - t, 3);
                shown = (k[0] >= ticks) ? target : (int) Math.round(from + (target - from) * ease);
                value.setText(String.valueOf(shown));
                if (k[0] >= ticks) anim.stop();
            });
            anim.start();
        }
    }

    /** Small box with 3 falling, rotating, bevelled crates. Owns its own 40 ms Timer. */
    static class CratePreviewBox extends JComponent {
        private static final int N = 3;
        private final float[] x = new float[N], y = new float[N], vy = new float[N];
        private final float[] ang = new float[N], spin = new float[N], size = new float[N];
        private final Random rnd = new Random();
        private Timer timer;

        CratePreviewBox() {
            Dimension d = new Dimension(200, 84);
            setPreferredSize(d);
            setMinimumSize(d);
            setMaximumSize(d);
            for (int i = 0; i < N; i++) {
                spawn(i, true);
            }
        }

        private void spawn(int i, boolean initial) {
            size[i] = 18 + rnd.nextInt(8);
            x[i] = 28 + i * 72 + rnd.nextInt(16) - 8;
            y[i] = initial ? -rnd.nextInt(90) : -size[i] - rnd.nextInt(40);
            vy[i] = 1.6f + rnd.nextFloat() * 1.4f;
            ang[i] = rnd.nextFloat() * 6.28f;
            spin[i] = (rnd.nextFloat() - 0.5f) * 0.22f;
        }

        @Override public void addNotify() {
            super.addNotify();
            if (timer == null) {
                timer = new Timer(40, e -> {
                    for (int i = 0; i < N; i++) {
                        y[i] += vy[i];
                        ang[i] += spin[i];
                        if (y[i] - size[i] > getHeight()) spawn(i, false);
                    }
                    repaint();
                });
            }
            timer.start();
        }

        @Override public void removeNotify() {
            if (timer != null) timer.stop();
            super.removeNotify();
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            RoundRectangle2D frame = new RoundRectangle2D.Float(0, 0, w - 1, h - 1, 18, 18);
            g2.setColor(CRATE_FRAME);
            g2.fill(frame);
            g2.setClip(frame);
            for (int i = 0; i < N; i++) drawCrate(g2, x[i], y[i], size[i], ang[i]);
            g2.setClip(null);
            g2.setColor(new Color(255, 255, 255, 28));
            g2.draw(frame);
            g2.dispose();
        }

        private void drawCrate(Graphics2D g2, float cx, float cy, float s, float a) {
            AffineTransform old = g2.getTransform();
            g2.translate(cx, cy);
            g2.rotate(a);
            float h = s / 2f, b = Math.max(3f, s * 0.16f);
            g2.setColor(new Color(0xC9, 0x8A, 0x3E));
            g2.fill(new java.awt.geom.Rectangle2D.Float(-h, -h, s, s));
            // light bevel (top / left)
            java.awt.geom.Path2D.Float light = new java.awt.geom.Path2D.Float();
            light.moveTo(-h, -h); light.lineTo(h, -h); light.lineTo(h - b, -h + b);
            light.lineTo(-h + b, -h + b); light.lineTo(-h + b, h - b); light.lineTo(-h, h); light.closePath();
            g2.setColor(new Color(0xEA, 0xB8, 0x74));
            g2.fill(light);
            // dark bevel (bottom / right)
            java.awt.geom.Path2D.Float dark = new java.awt.geom.Path2D.Float();
            dark.moveTo(h, h); dark.lineTo(-h, h); dark.lineTo(-h + b, h - b);
            dark.lineTo(h - b, h - b); dark.lineTo(h - b, -h + b); dark.lineTo(h, -h); dark.closePath();
            g2.setColor(new Color(0x8A, 0x55, 0x22));
            g2.fill(dark);
            // inner panel + braces
            g2.setColor(new Color(0xB5, 0x76, 0x30));
            g2.fill(new java.awt.geom.Rectangle2D.Float(-h + b, -h + b, s - 2 * b, s - 2 * b));
            g2.setColor(new Color(0x7A, 0x4A, 0x1C));
            g2.setStroke(new BasicStroke(1.4f));
            g2.draw(new java.awt.geom.Line2D.Float(-h + b, -h + b, h - b, h - b));
            g2.draw(new java.awt.geom.Line2D.Float(-h + b, h - b, h - b, -h + b));
            g2.setColor(new Color(0x4F, 0x2E, 0x0F));
            g2.draw(new java.awt.geom.Rectangle2D.Float(-h, -h, s, s));
            g2.setTransform(old);
        }
    }

    // ================================================================== drawers
    static class ItemOpt {
        final int id;
        final String label;
        final int avail;

        ItemOpt(int id, String label, int avail) { this.id = id; this.label = label; this.avail = avail; }

        @Override public String toString() { return label; }
    }

    /** The single inner content panel held by a drawer dialog. */
    abstract class Drawer extends JPanel {
        final int branch;
        final String title;

        Drawer(int branch, String title) {
            super(new BorderLayout());
            this.branch = branch;
            this.title = title;
            setBackground(WORK);
        }

        void init() {
            JPanel head = new JPanel(new BorderLayout());
            head.setBackground(Color.WHITE);
            head.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, LINE), new EmptyBorder(12, 16, 12, 12)));
            JLabel t = new JLabel(title);
            t.setFont(new Font("SansSerif", Font.BOLD, 15));
            t.setForeground(INK);
            RoundedButton hide = new RoundedButton("\u00D7 Hide", NAVY, 14);
            hide.setFont(new Font("SansSerif", Font.BOLD, 12));
            hide.setPreferredSize(new Dimension(80, 30));
            hide.addActionListener(e -> hideBranch(branch));
            head.add(t, BorderLayout.CENTER);
            head.add(hide, BorderLayout.EAST);
            add(head, BorderLayout.NORTH);

            JComponent body = buildBody();
            body.setBorder(new EmptyBorder(12, 14, 12, 14));
            JScrollPane bodyScroll = new JScrollPane(body,
                    JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                    JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
            bodyScroll.setBorder(null);
            bodyScroll.setOpaque(false);
            bodyScroll.getViewport().setOpaque(false);
            bodyScroll.getVerticalScrollBar().setUnitIncrement(18);
            add(bodyScroll, BorderLayout.CENTER);
            setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, new Color(0xD5,0xDF,0xEE)));
        }

        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2=(Graphics2D)g.create();
            g2.setPaint(new GradientPaint(0,0,new Color(10,18,35,105),3,0,new Color(10,18,35,0)));
            g2.fillRect(0,0,4,getHeight());
            g2.dispose();
        }

        abstract JComponent buildBody();

        abstract void refreshData();
    }

    // ---------------------------------------------------------------- 1. Property and stock registry
    class RosterDrawer extends Drawer {
        private final JTextField tfSearch = new JTextField();
        private final JTextField tfCode = new JTextField();
        private final JTextField tfName = new JTextField();
        private final JTextField tfOffice = new JTextField();
        private final JSpinner spTotal = new JSpinner(new SpinnerNumberModel(0, 0, 1000000, 1));
        private final JSpinner spReorder = new JSpinner(new SpinnerNumberModel(0, 0, 1000000, 1));
        private final DefaultTableModel tm = model("Code", "Item", "Office", "Avail", "Total", "Reorder");
        private final JTable table = styledTable(tm);
        private final List<Object[]> all = new ArrayList<>();

        RosterDrawer(int branch, String title) { super(branch, title); }

        @Override JComponent buildBody() {
            JPanel p = new JPanel(new BorderLayout(0, 10));
            p.setOpaque(false);

            JPanel top = new JPanel(new BorderLayout(6, 0));
            top.setOpaque(false);
            top.add(small("Search"), BorderLayout.WEST);
            top.add(tfSearch, BorderLayout.CENTER);
            tfSearch.addKeyListener(new KeyAdapter() {
                @Override public void keyReleased(KeyEvent e) { applyFilter(); }
            });
            p.add(top, BorderLayout.NORTH);

            table.getColumnModel().getColumn(0).setPreferredWidth(60);
            table.getColumnModel().getColumn(1).setPreferredWidth(140);
            table.getColumnModel().getColumn(2).setPreferredWidth(70);
            table.getColumnModel().getColumn(3).setPreferredWidth(40);
            table.getColumnModel().getColumn(4).setPreferredWidth(40);
            table.getColumnModel().getColumn(5).setPreferredWidth(50);
            table.getSelectionModel().addListSelectionListener(e -> {
                if (e.getValueIsAdjusting()) return;
                int r = table.getSelectedRow();
                if (r < 0) return;
                tfCode.setText(str(tm.getValueAt(r, 0)));
                tfName.setText(str(tm.getValueAt(r, 1)));
                tfOffice.setText(str(tm.getValueAt(r, 2)));
                spTotal.setValue(Integer.parseInt(str(tm.getValueAt(r, 4)).isEmpty() ? "0" : str(tm.getValueAt(r, 4))));
                spReorder.setValue(Integer.parseInt(str(tm.getValueAt(r, 5)).isEmpty() ? "0" : str(tm.getValueAt(r, 5))));
            });
            JScrollPane sp = new JScrollPane(table);
            sp.setBorder(BorderFactory.createLineBorder(LINE));
            p.add(sp, BorderLayout.CENTER);

            RoundedPanel form = new RoundedPanel(new GridBagLayout(), Color.WHITE, 16);
            form.setBorder(new EmptyBorder(12, 14, 12, 14));
            addRow(form, 0, "Item code", tfCode);
            addRow(form, 1, "Item name", tfName);
            addRow(form, 2, "Office", tfOffice);
            addRow(form, 3, "Total qty", spTotal);
            addRow(form, 4, "Reorder level", spReorder);
            JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            btns.setOpaque(false);
            RoundedButton clear = new RoundedButton("Clear", new Color(0x7B879F), 14);
            clear.setPreferredSize(new Dimension(80, 32));
            clear.addActionListener(e -> clearForm());
            RoundedButton save = new RoundedButton("Add / Update item", ACCENT, 14);
            save.setPreferredSize(new Dimension(150, 32));
            save.addActionListener(e -> save());
            btns.add(clear);
            btns.add(save);
            GridBagConstraints g = new GridBagConstraints();
            g.gridx = 0; g.gridy = 5; g.gridwidth = 2; g.fill = GridBagConstraints.HORIZONTAL;
            g.insets = new Insets(8, 0, 0, 0);
            form.add(btns, g);
            p.add(form, BorderLayout.SOUTH);
            return p;
        }

        private void clearForm() {
            tfCode.setText(""); tfName.setText(""); tfOffice.setText("");
            spTotal.setValue(0); spReorder.setValue(0);
            table.clearSelection();
        }

        private void applyFilter() {
            String q = tfSearch.getText().trim().toLowerCase();
            tm.setRowCount(0);
            for (Object[] r : all) {
                String hay = (str(r[1]) + " " + str(r[2]) + " " + str(r[3])).toLowerCase();
                if (q.isEmpty() || hay.contains(q)) {
                    tm.addRow(new Object[]{str(r[1]), str(r[2]), str(r[3]), num(r[4]), num(r[5]), num(r[6])});
                }
            }
        }

        @Override void refreshData() {
            try {
                all.clear();
                all.addAll(run("SELECT item_id, item_code, item_name, office, available_qty, total_qty, reorder_level "
                        + "FROM items ORDER BY item_name").rows);
                applyFilter();
            } catch (RuntimeException ex) {
                fail(ex);
            }
        }

        private void save() {
            String code = tfCode.getText().trim();
            String name = tfName.getText().trim();
            String office = tfOffice.getText().trim();
            int total = (Integer) spTotal.getValue();
            int reorder = (Integer) spReorder.getValue();
            if (code.isEmpty() || name.isEmpty()) {
                warn("Item code and item name are required.");
                return;
            }
            try (Connection c = DB.getConnection()) {
                c.setAutoCommit(false);
                try {
                    int itemId = -1, oldTotal = 0;
                    try (PreparedStatement ps = c.prepareStatement(
                            "SELECT item_id, total_qty FROM items WHERE item_code = ? FOR UPDATE")) {
                        ps.setString(1, code);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) { itemId = rs.getInt(1); oldTotal = rs.getInt(2); }
                        }
                    }
                    if (itemId > 0) {
                        int delta = total - oldTotal;
                        try (PreparedStatement ps = c.prepareStatement(
                                "UPDATE items SET item_name=?, office=?, total_qty=?, "
                                        + "available_qty=GREATEST(available_qty + ?, 0), reorder_level=? WHERE item_id=?")) {
                            ps.setString(1, name);
                            ps.setString(2, office);
                            ps.setInt(3, total);
                            ps.setInt(4, delta);
                            ps.setInt(5, reorder);
                            ps.setInt(6, itemId);
                            ps.executeUpdate();
                        }
                        if (delta != 0) log(c, itemId, "ADJUST", delta, code);
                    } else {
                        try (PreparedStatement ps = c.prepareStatement(
                                "INSERT INTO items(item_code, item_name, office, total_qty, available_qty, reorder_level) "
                                        + "VALUES(?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                            ps.setString(1, code);
                            ps.setString(2, name);
                            ps.setString(3, office);
                            ps.setInt(4, total);
                            ps.setInt(5, total);
                            ps.setInt(6, reorder);
                            ps.executeUpdate();
                            try (ResultSet k = ps.getGeneratedKeys()) {
                                if (k.next()) itemId = k.getInt(1);
                            }
                        }
                        if (itemId > 0) log(c, itemId, "NEW ITEM", total, code);
                    }
                    c.commit();
                } catch (Exception ex) {
                    c.rollback();
                    throw ex;
                }
            } catch (Exception ex) {
                fail(ex);
                return;
            }
            refreshData();
            refreshOverview();
        }
    }

    // ---------------------------------------------------------------- 2. Asset, issuance and supply requisition
    class ReleaseDrawer extends Drawer {
        private final JTextField tfName = new JTextField();
        private final JTextField tfBorrowerId = new JTextField();
        private final JSpinner spDue = new JSpinner(new SpinnerDateModel(
                new java.util.Date(System.currentTimeMillis() + 3L * 86400000L), null, null, Calendar.DAY_OF_MONTH));
        private final JComboBox<ItemOpt> cbItem = new JComboBox<>();
        private final JSpinner spQty = new JSpinner(new SpinnerNumberModel(1, 1, 100000, 1));
        private final DefaultTableModel cartModel = model("Item", "Qty");
        private final JTable cartTable = styledTable(cartModel);
        private final List<Object[]> cart = new ArrayList<>(); // {ItemOpt, Integer}

        ReleaseDrawer(int branch, String title) { super(branch, title); }

        @Override JComponent buildBody() {
            JPanel p = new JPanel(new BorderLayout(0, 12));
            p.setOpaque(false);
            styleInput(tfName); styleInput(tfBorrowerId); styleInput(cbItem); styleInput(spQty);
            // Style the date editor itself, not the outer spinner. Styling both layers
            // consumes the editor's narrow width and clips/overlaps the date text.
            // Keep controls compact and within the drawer's usable width.
            Dimension fieldSize = new Dimension(220, 36);
            for (JComponent field : new JComponent[]{tfName, tfBorrowerId, cbItem, spDue, spQty}) {
                field.setPreferredSize(fieldSize);
                field.setMinimumSize(new Dimension(90, 34));
                field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
            }
            // Use a wide, left-aligned date editor so the complete return date is visible.
            JSpinner.DateEditor dateEditor = new JSpinner.DateEditor(spDue, "MMM dd, yyyy");
            spDue.setEditor(dateEditor);
            JFormattedTextField dueField = dateEditor.getTextField();
            dueField.setFont(new Font("SansSerif", Font.PLAIN, 13));
            dueField.setForeground(INK);
            dueField.setBackground(new Color(0xFF, 0xFB, 0xF7));
            dueField.setCaretColor(ACCENT);
            dueField.setHorizontalAlignment(JTextField.LEFT);
            dueField.setColumns(14);
            // Keep padding small so the full date remains visible beside the spinner arrows.
            dueField.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(0xE3, 0xBD, 0xAA), 1, true),
                    new EmptyBorder(3, 7, 3, 5)));
            dueField.setPreferredSize(new Dimension(184, 34));
            dueField.setMinimumSize(new Dimension(165, 32));
            spDue.setFont(new Font("SansSerif", Font.PLAIN, 13));
            spDue.setBorder(BorderFactory.createLineBorder(new Color(0xE3, 0xBD, 0xAA), 1, true));
            spDue.setPreferredSize(new Dimension(230, 36));
            spDue.setMinimumSize(new Dimension(190, 34));

            RoundedPanel hero = new RoundedPanel(new BorderLayout(0, 5), new Color(0x6A,0x42,0x43), 20);
            hero.setBorder(new EmptyBorder(15, 17, 15, 17));
            JLabel eyebrow = new JLabel("LAB INVENTORY  /  NEW TRANSACTION");
            eyebrow.setFont(new Font("SansSerif", Font.BOLD, 10));
            eyebrow.setForeground(new Color(0xF6,0xCE,0xB9));
            JLabel headline = new JLabel("Create a borrow request");
            headline.setFont(new Font("SansSerif", Font.BOLD, 19));
            headline.setForeground(Color.WHITE);
            JLabel sub = new JLabel("Add the borrower, choose equipment, then issue a receipt.");
            sub.setFont(new Font("SansSerif", Font.PLAIN, 11));
            sub.setForeground(new Color(0xF5,0xE4,0xDC));
            JPanel words = new JPanel(); words.setOpaque(false); words.setLayout(new BoxLayout(words, BoxLayout.Y_AXIS));
            words.add(eyebrow); words.add(Box.createVerticalStrut(5)); words.add(headline); words.add(Box.createVerticalStrut(3)); words.add(sub);
            hero.add(words, BorderLayout.CENTER);
            p.add(hero, BorderLayout.NORTH);

            JPanel center = new JPanel(new BorderLayout(0, 11)); center.setOpaque(false);
            RoundedPanel who = new RoundedPanel(new GridBagLayout(), CREAM, 18);
            who.setBorder(new EmptyBorder(13, 15, 13, 15));
            JLabel borrowerTitle = new JLabel("01  BORROWER DETAILS");
            borrowerTitle.setFont(new Font("SansSerif", Font.BOLD, 11)); borrowerTitle.setForeground(new Color(0xA2,0x65,0x55));
            GridBagConstraints titleG = new GridBagConstraints(); titleG.gridx=0; titleG.gridy=0; titleG.gridwidth=2; titleG.anchor=GridBagConstraints.WEST; titleG.insets=new Insets(0,0,8,0); who.add(borrowerTitle,titleG);
            addRow(who, 1, "Full name", tfName);
            addRow(who, 2, "Borrower ID", tfBorrowerId);
            addRow(who, 3, "Return by", spDue);
            center.add(who, BorderLayout.NORTH);

            RoundedPanel pick = new RoundedPanel(new BorderLayout(0, 9), CREAM, 18);
            pick.setBorder(new EmptyBorder(13, 15, 13, 15));
            JPanel pickTop = new JPanel(new GridLayout(0,1,0,4)); pickTop.setOpaque(false);
            JLabel pickTitle = new JLabel("02  SELECT EQUIPMENT"); pickTitle.setFont(new Font("SansSerif",Font.BOLD,11)); pickTitle.setForeground(new Color(0xA2,0x65,0x55));
            JLabel pickHint = new JLabel("Only items with available stock are listed."); pickHint.setFont(new Font("SansSerif",Font.PLAIN,11)); pickHint.setForeground(MUTED);
            pickTop.add(pickTitle); pickTop.add(pickHint); pick.add(pickTop,BorderLayout.NORTH);
            JPanel controls = new JPanel(new GridBagLayout()); controls.setOpaque(false);
            addRow(controls,0,"Equipment",cbItem); addRow(controls,1,"Quantity",spQty);
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT,8,0)); actions.setOpaque(false);
            RoundedButton rm = new RoundedButton("Remove selected", new Color(0x9A,0x77,0x70), 14); rm.setPreferredSize(new Dimension(132,34));
            rm.addActionListener(e -> { int r=cartTable.getSelectedRow(); if(r>=0){cart.remove(r);cartModel.removeRow(r);} });
            RoundedButton add = new RoundedButton("＋  Add to list", ACCENT, 14); add.setPreferredSize(new Dimension(130,34)); add.addActionListener(e -> addLine());
            actions.add(rm); actions.add(add);
            GridBagConstraints ag = new GridBagConstraints(); ag.gridx=0; ag.gridy=2; ag.gridwidth=2; ag.fill=GridBagConstraints.HORIZONTAL; ag.insets=new Insets(8,0,0,0); controls.add(actions,ag);
            pick.add(controls,BorderLayout.CENTER);
            center.add(pick,BorderLayout.CENTER);

            RoundedPanel cartCard = new RoundedPanel(new BorderLayout(0,7), CREAM, 18);
            cartCard.setBorder(new EmptyBorder(12,15,12,15));
            JPanel cartHead = new JPanel(new BorderLayout()); cartHead.setOpaque(false);
            JLabel cartTitle = new JLabel("03  BORROW LIST"); cartTitle.setFont(new Font("SansSerif",Font.BOLD,11)); cartTitle.setForeground(new Color(0xA2,0x65,0x55));
            JLabel cartCount = new JLabel("ITEMS YOU'RE ISSUING"); cartCount.setFont(new Font("SansSerif",Font.BOLD,9)); cartCount.setForeground(MUTED);
            cartHead.add(cartTitle,BorderLayout.WEST); cartHead.add(cartCount,BorderLayout.EAST); cartCard.add(cartHead,BorderLayout.NORTH);
            cartTable.setRowHeight(31); cartTable.setFillsViewportHeight(true);
            JScrollPane sp = new JScrollPane(cartTable); sp.setPreferredSize(new Dimension(10,112)); sp.setBorder(BorderFactory.createLineBorder(new Color(0xE7,0xC9,0xBA),1,true));
            cartCard.add(sp,BorderLayout.CENTER);
            center.add(cartCard,BorderLayout.SOUTH);
            p.add(center,BorderLayout.CENTER);

            RoundedButton issue = new RoundedButton("ISSUE BORROW  →  PRINT RECEIPT", GREEN, 17);
            issue.setFont(new Font("SansSerif",Font.BOLD,13)); issue.setPreferredSize(new Dimension(10,48));
            issue.addActionListener(e -> issue());
            JPanel footer = new JPanel(new BorderLayout(0,5)); footer.setOpaque(false);
            JLabel footnote = new JLabel("Review the borrower and quantities before issuing."); footnote.setFont(new Font("SansSerif",Font.PLAIN,10)); footnote.setForeground(MUTED);
            footer.add(footnote,BorderLayout.NORTH); footer.add(issue,BorderLayout.CENTER); p.add(footer,BorderLayout.SOUTH);
            p.setPreferredSize(new Dimension(470, 790));
            return p;
        }

        @Override void refreshData() {
            try {
                Object sel = cbItem.getSelectedItem();
                int selId = sel instanceof ItemOpt ? ((ItemOpt) sel).id : -1;
                cbItem.removeAllItems();
                Result r = run("SELECT item_id, item_code, item_name, available_qty FROM items "
                        + "WHERE available_qty > 0 ORDER BY item_name");
                for (Object[] row : r.rows) {
                    ItemOpt o = new ItemOpt(num(row[0]),
                            str(row[1]) + " - " + str(row[2]) + " (" + num(row[3]) + " avail)", num(row[3]));
                    cbItem.addItem(o);
                    if (o.id == selId) cbItem.setSelectedItem(o);
                }
            } catch (RuntimeException ex) {
                fail(ex);
            }
        }

        private void addLine() {
            try {
                spQty.commitEdit();
            } catch (java.text.ParseException ex) {
                warn("Enter a valid whole-number quantity.");
                spQty.requestFocusInWindow();
                return;
            }
            ItemOpt selected = (ItemOpt) cbItem.getSelectedItem();
            if (selected == null) { warn("No available item selected."); return; }
            int requested = ((Number) spQty.getValue()).intValue();
            if (requested < 1) { warn("Quantity must be at least 1."); return; }

            int alreadyInCart = 0;
            int existingRow = -1;
            for (int i = 0; i < cart.size(); i++) {
                ItemOpt current = (ItemOpt) cart.get(i)[0];
                if (current.id == selected.id) {
                    alreadyInCart = ((Number) cart.get(i)[1]).intValue();
                    existingRow = i;
                    break;
                }
            }

            try {
                Result live = run("SELECT available_qty FROM items WHERE item_id = ?", selected.id);
                if (live.rows.isEmpty()) { warn("That item no longer exists. Refresh the borrow window."); refreshData(); return; }
                int available = num(live.rows.get(0)[0]);
                if (alreadyInCart + requested > available) {
                    warn("Only " + available + " unit(s) are currently available; "
                            + alreadyInCart + " already in your borrow list.");
                    refreshData();
                    return;
                }
            } catch (RuntimeException ex) {
                fail(ex);
                return;
            }

            if (existingRow >= 0) {
                int newQty = alreadyInCart + requested;
                cart.get(existingRow)[1] = newQty;
                cartModel.setValueAt(newQty, existingRow, 1);
            } else {
                cart.add(new Object[]{selected, requested});
                cartModel.addRow(new Object[]{selected.label, requested});
            }
            spQty.setValue(1);
        }

        private void issue() {
            String name = tfName.getText().trim();
            String bid = tfBorrowerId.getText().trim();
            if (name.isEmpty()) { warn("Borrower name is required."); tfName.requestFocusInWindow(); return; }
            if (cart.isEmpty()) { warn("Add at least one item to the borrow list."); cbItem.requestFocusInWindow(); return; }

            LocalDate due;
            try {
                // Commit text typed into the date editor before reading the spinner value.
                spDue.commitEdit();
                due = new java.sql.Date(((java.util.Date) spDue.getValue()).getTime()).toLocalDate();
            } catch (Exception ex) {
                warn("Please choose a valid return date.");
                return;
            }
            if (due.isBefore(LocalDate.now())) { warn("Return date cannot be in the past."); return; }

            // Short unique receipt number; fits the seed schema's VARCHAR(30).
            String receipt = "DEIHS-" + new SimpleDateFormat("yyMMddHHmmss").format(new java.util.Date())
                    + "-" + ThreadLocalRandom.current().nextInt(1000, 10000);
            int loanId = 0;
            try (Connection c = DB.getConnection()) {
                c.setAutoCommit(false);
                try {
                    try (PreparedStatement ps = c.prepareStatement(
                            "INSERT INTO loans(receipt_no, borrower_name, borrower_id, due_date, status) "
                                    + "VALUES(?,?,?,?, 'BORROWED')", Statement.RETURN_GENERATED_KEYS)) {
                        ps.setString(1, receipt);
                        ps.setString(2, name);
                        ps.setString(3, bid);
                        ps.setDate(4, java.sql.Date.valueOf(due));
                        if (ps.executeUpdate() != 1) throw new SQLException("Could not create the loan record.");
                        try (ResultSet keys = ps.getGeneratedKeys()) {
                            if (!keys.next()) throw new SQLException("The database did not return a loan ID.");
                            loanId = keys.getInt(1);
                        }
                    }

                    // Lock and re-check each stock row inside the transaction to prevent overselling.
                    for (Object[] line : cart) {
                        ItemOpt item = (ItemOpt) line[0];
                        int qty = ((Number) line[1]).intValue();
                        if (qty < 1) throw new SQLException("Invalid quantity for " + item.label);
                        int available;
                        try (PreparedStatement ps = c.prepareStatement(
                                "SELECT available_qty FROM items WHERE item_id = ? FOR UPDATE")) {
                            ps.setInt(1, item.id);
                            try (ResultSet rs = ps.executeQuery()) {
                                if (!rs.next()) throw new SQLException("Item no longer exists: " + item.label);
                                available = rs.getInt(1);
                            }
                        }
                        if (available < qty) {
                            throw new SQLException("Not enough stock for " + item.label + ". Available now: " + available);
                        }
                        try (PreparedStatement ps = c.prepareStatement(
                                "UPDATE items SET available_qty = available_qty - ? WHERE item_id = ? AND available_qty >= ?")) {
                            ps.setInt(1, qty);
                            ps.setInt(2, item.id);
                            ps.setInt(3, qty);
                            if (ps.executeUpdate() != 1) throw new SQLException("Stock changed while issuing " + item.label);
                        }
                        try (PreparedStatement ps = c.prepareStatement(
                                "INSERT INTO loan_items(loan_id, item_id, qty_borrowed, qty_returned) VALUES(?,?,?,0)")) {
                            ps.setInt(1, loanId);
                            ps.setInt(2, item.id);
                            ps.setInt(3, qty);
                            if (ps.executeUpdate() != 1) throw new SQLException("Could not save loan item: " + item.label);
                        }
                        log(c, item.id, "ISSUE", -qty, receipt);
                    }
                    c.commit();
                } catch (Exception ex) {
                    try { c.rollback(); } catch (SQLException rollbackEx) { ex.addSuppressed(rollbackEx); }
                    throw ex;
                }
            } catch (Exception ex) {
                fail(ex);
                return;
            }

            cart.clear();
            cartModel.setRowCount(0);
            tfName.setText("");
            tfBorrowerId.setText("");
            spQty.setValue(1);
            refreshData();
            refreshOverview();
            openReceiptForLoan(loanId);
        }

    }

    // ---------------------------------------------------------------- 3. Equipment turnover
    class LedgerDrawer extends Drawer {
        private final DefaultTableModel tm = model("Receipt", "Borrower", "Item", "Out", "Due", "Late");
        private final JTable table = styledTable(tm);
        private final JCheckBox cbOverdue = new JCheckBox("Overdue only");
        private final List<Object[]> shown = new ArrayList<>();

        LedgerDrawer(int branch, String title) { super(branch, title); }

        @Override JComponent buildBody() {
            JPanel p = new JPanel(new BorderLayout(0, 10));
            p.setOpaque(false);

            JPanel top = new JPanel(new BorderLayout());
            top.setOpaque(false);
            cbOverdue.setOpaque(false);
            cbOverdue.setFont(new Font("SansSerif", Font.PLAIN, 12));
            cbOverdue.addActionListener(e -> refreshData());
            top.add(cbOverdue, BorderLayout.WEST);
            top.add(small("outstanding lines only"), BorderLayout.EAST);
            p.add(top, BorderLayout.NORTH);

            table.getColumnModel().getColumn(0).setPreferredWidth(110);
            table.getColumnModel().getColumn(1).setPreferredWidth(90);
            table.getColumnModel().getColumn(2).setPreferredWidth(120);
            table.getColumnModel().getColumn(3).setPreferredWidth(30);
            table.getColumnModel().getColumn(4).setPreferredWidth(70);
            table.getColumnModel().getColumn(5).setPreferredWidth(40);
            table.getColumnModel().getColumn(5).setCellRenderer(new DefaultTableCellRenderer() {
                @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
                    Component comp = super.getTableCellRendererComponent(t, v, s, f, r, c);
                    comp.setForeground(num(v) > 0 ? RED : INK);
                    return comp;
                }
            });
            JScrollPane sp = new JScrollPane(table);
            sp.setBorder(BorderFactory.createLineBorder(LINE));
            p.add(sp, BorderLayout.CENTER);

            JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            btns.setOpaque(false);
            RoundedButton view = new RoundedButton("View receipt", new Color(0x7B879F), 14);
            view.setPreferredSize(new Dimension(120, 34));
            view.addActionListener(e -> {
                int r = table.getSelectedRow();
                if (r >= 0) openReceiptForLoan(num(shown.get(r)[0]));
            });
            RoundedButton ret = new RoundedButton("Return selected", GREEN, 14);
            ret.setPreferredSize(new Dimension(140, 34));
            ret.addActionListener(e -> returnSelected());
            btns.add(view);
            btns.add(ret);
            p.add(btns, BorderLayout.SOUTH);
            return p;
        }

        @Override void refreshData() {
            try {
                Result r = run(OUTSTANDING_SQL);
                shown.clear();
                tm.setRowCount(0);
                for (Object[] row : r.rows) {
                    int late = num(row[7]);
                    if (cbOverdue.isSelected() && late <= 0) continue;
                    shown.add(row);
                    tm.addRow(new Object[]{str(row[1]), str(row[2]), str(row[3]) + " - " + str(row[4]),
                            num(row[5]), fmt(row[6]), Math.max(late, 0)});
                }
            } catch (RuntimeException ex) {
                fail(ex);
            }
        }

        private void returnSelected() {
            int r = table.getSelectedRow();
            if (r < 0) { warn("Select a line to return."); return; }
            Object[] row = shown.get(r);
            int loanId = num(row[0]);
            int out = num(row[5]);
            int loanItemId = num(row[8]);
            int itemId = num(row[9]);
            String receipt = str(row[1]);

            JSpinner sp = new JSpinner(new SpinnerNumberModel(out, 1, out, 1));
            JPanel pn = new JPanel(new BorderLayout(0, 6));
            pn.add(new JLabel(str(row[3]) + " - " + str(row[4]) + "  (" + out + " out)"), BorderLayout.NORTH);
            pn.add(sp, BorderLayout.CENTER);
            int ok = JOptionPane.showConfirmDialog(DashboardFrame.this, pn, "Quantity returned",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (ok != JOptionPane.OK_OPTION) return;
            int q = (Integer) sp.getValue();

            try (Connection c = DB.getConnection()) {
                c.setAutoCommit(false);
                try {
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE loan_items SET qty_returned = qty_returned + ? "
                                    + "WHERE loan_item_id = ? AND qty_borrowed - qty_returned >= ?")) {
                        ps.setInt(1, q);
                        ps.setInt(2, loanItemId);
                        ps.setInt(3, q);
                        if (ps.executeUpdate() == 0) throw new SQLException("This line was already updated. Refresh and try again.");
                    }
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE items SET available_qty = LEAST(available_qty + ?, total_qty) WHERE item_id = ?")) {
                        ps.setInt(1, q);
                        ps.setInt(2, itemId);
                        ps.executeUpdate();
                    }
                    log(c, itemId, "RETURN", q, receipt);
                    int stillOut = 0;
                    try (PreparedStatement ps = c.prepareStatement(
                            "SELECT COUNT(*) FROM loan_items WHERE loan_id = ? AND qty_borrowed > qty_returned")) {
                        ps.setInt(1, loanId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) stillOut = rs.getInt(1);
                        }
                    }
                    if (stillOut == 0) {
                        try (PreparedStatement ps = c.prepareStatement("UPDATE loans SET status = 'RETURNED' WHERE loan_id = ?")) {
                            ps.setInt(1, loanId);
                            ps.executeUpdate();
                        }
                    }
                    c.commit();
                } catch (Exception ex) {
                    c.rollback();
                    throw ex;
                }
            } catch (Exception ex) {
                fail(ex);
                return;
            }
            refreshData();
            refreshOverview();
        }
    }

    // ---------------------------------------------------------------- 4. Property reports and Excel export
    class ReceiptDrawer extends Drawer {
        private final DefaultTableModel tm = model("Receipt", "Borrower", "Due", "Status");
        private final JTable table = styledTable(tm);
        private final JEditorPane preview = new JEditorPane("text/html", "<html><body></body></html>");
        private final JComboBox<String> cbReport = new JComboBox<>(new String[]{
                "Property and stock registry", "Loans and issued lines", "Audit logs (stock movements)"});
        private final List<Integer> loanIds = new ArrayList<>();

        ReceiptDrawer(int branch, String title) { super(branch, title); }

        @Override JComponent buildBody() {
            JPanel p = new JPanel(new BorderLayout(0, 10));
            p.setOpaque(false);

            table.getColumnModel().getColumn(0).setPreferredWidth(130);
            table.getColumnModel().getColumn(1).setPreferredWidth(110);
            table.getColumnModel().getColumn(2).setPreferredWidth(70);
            table.getColumnModel().getColumn(3).setPreferredWidth(70);
            table.getSelectionModel().addListSelectionListener(e -> {
                if (e.getValueIsAdjusting()) return;
                int r = table.getSelectedRow();
                if (r >= 0 && r < loanIds.size()) showReceipt(loanIds.get(r));
            });
            JScrollPane sp = new JScrollPane(table);
            sp.setBorder(BorderFactory.createLineBorder(LINE));
            sp.setPreferredSize(new Dimension(10, 170));
            p.add(sp, BorderLayout.NORTH);

            preview.setEditable(false);
            JScrollPane ps = new JScrollPane(preview);
            ps.setBorder(BorderFactory.createLineBorder(LINE));
            p.add(ps, BorderLayout.CENTER);

            JPanel bottom = new JPanel(new GridLayout(2, 1, 0, 8));
            bottom.setOpaque(false);
            RoundedButton print = new RoundedButton("Print selected receipt", ACCENT, 14);
            print.setPreferredSize(new Dimension(10, 34));
            print.addActionListener(e -> {
                try {
                    preview.print();
                } catch (PrinterException ex) {
                    warn("Could not print: " + ex.getMessage());
                }
            });
            JPanel exp = new JPanel(new BorderLayout(8, 0));
            exp.setOpaque(false);
            exp.add(cbReport, BorderLayout.CENTER);
            RoundedButton export = new RoundedButton("Export to Excel", GREEN, 14);
            export.setPreferredSize(new Dimension(130, 34));
            export.addActionListener(e -> exportReport());
            exp.add(export, BorderLayout.EAST);
            bottom.add(print);
            bottom.add(exp);
            p.add(bottom, BorderLayout.SOUTH);
            return p;
        }

        @Override void refreshData() {
            try {
                int keep = table.getSelectedRow() >= 0 && table.getSelectedRow() < loanIds.size()
                        ? loanIds.get(table.getSelectedRow()) : -1;
                loanIds.clear();
                tm.setRowCount(0);
                Result r = run("SELECT loan_id, receipt_no, borrower_name, due_date, status FROM loans "
                        + "ORDER BY loan_id DESC LIMIT 200");
                for (Object[] row : r.rows) {
                    loanIds.add(num(row[0]));
                    tm.addRow(new Object[]{str(row[1]), str(row[2]), fmt(row[3]), str(row[4])});
                }
                if (keep > 0) selectLoan(keep);
            } catch (RuntimeException ex) {
                fail(ex);
            }
        }

        void selectLoan(int loanId) {
            int idx = loanIds.indexOf(loanId);
            if (idx < 0) {
                refreshDataQuiet();
                idx = loanIds.indexOf(loanId);
            }
            if (idx >= 0) {
                table.setRowSelectionInterval(idx, idx);
                table.scrollRectToVisible(table.getCellRect(idx, 0, true));
                showReceipt(loanId);
            }
        }

        private void refreshDataQuiet() {
            try {
                loanIds.clear();
                tm.setRowCount(0);
                Result r = run("SELECT loan_id, receipt_no, borrower_name, due_date, status FROM loans "
                        + "ORDER BY loan_id DESC LIMIT 200");
                for (Object[] row : r.rows) {
                    loanIds.add(num(row[0]));
                    tm.addRow(new Object[]{str(row[1]), str(row[2]), fmt(row[3]), str(row[4])});
                }
            } catch (RuntimeException ex) {
                fail(ex);
            }
        }

        private void showReceipt(int loanId) {
            try {
                preview.setText(receiptHtml(loanId));
                preview.setCaretPosition(0);
            } catch (RuntimeException ex) {
                fail(ex);
            }
        }

        private String receiptHtml(int loanId) {
            Result head = run("SELECT receipt_no, borrower_name, borrower_id, due_date, status, created_at "
                    + "FROM loans WHERE loan_id = ?", loanId);
            if (head.rows.isEmpty()) return "<html><body><p>Receipt not found.</p></body></html>";
            Object[] h = head.rows.get(0);
            Result lines = run("SELECT i.item_code, i.item_name, li.qty_borrowed, li.qty_returned "
                    + "FROM loan_items li JOIN items i ON i.item_id = li.item_id WHERE li.loan_id = ? ORDER BY i.item_name", loanId);
            StringBuilder sb = new StringBuilder("<html><body style='font-family:sans-serif;font-size:10pt'>");
            sb.append("<h3>DEIHS Laboratory - Borrow Receipt</h3>");
            sb.append("<p><b>Receipt:</b> ").append(DB.esc(str(h[0]))).append("<br>");
            sb.append("<b>Borrower:</b> ").append(DB.esc(str(h[1]))).append(" (ID ").append(DB.esc(str(h[2]))).append(")<br>");
            sb.append("<b>Issued:</b> ").append(DB.esc(fmt(h[5]))).append("<br>");
            sb.append("<b>Due:</b> ").append(DB.esc(fmt(h[3]))).append("<br>");
            sb.append("<b>Status:</b> ").append(DB.esc(str(h[4]))).append("</p>");
            sb.append("<table border='1' cellspacing='0' cellpadding='3' width='100%'>");
            sb.append("<tr bgcolor='#DDE3F3'><th>Code</th><th>Item</th><th>Borrowed</th><th>Returned</th></tr>");
            for (Object[] r : lines.rows) {
                sb.append("<tr>").append(td(r[0])).append(td(r[1])).append(td(num(r[2]))).append(td(num(r[3]))).append("</tr>");
            }
            sb.append("</table>");
            sb.append("<p><br>Borrower signature: ______________________<br>Issued by: ").append(DB.esc(signedInUser)).append("</p>");
            sb.append("</body></html>");
            return sb.toString();
        }

        private void exportReport() {
            int which = cbReport.getSelectedIndex();
            String sql;
            String base;
            if (which == 0) {
                sql = "SELECT item_code, item_name, office, total_qty, available_qty, reorder_level FROM items ORDER BY item_name";
                base = "property_registry";
            } else if (which == 1) {
                sql = "SELECT l.receipt_no, l.borrower_name, l.borrower_id, l.due_date, l.status, i.item_code, i.item_name, "
                        + "li.qty_borrowed, li.qty_returned FROM loans l JOIN loan_items li ON li.loan_id = l.loan_id "
                        + "JOIN items i ON i.item_id = li.item_id ORDER BY l.loan_id DESC";
                base = "loans_report";
            } else {
                sql = "SELECT s.created_at, i.item_code, i.item_name, s.action, s.qty_change, s.ref_no "
                        + "FROM stock_logs s LEFT JOIN items i ON i.item_id = s.item_id ORDER BY s.log_id DESC";
                base = "audit_logs";
            }
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new File(base + "_" + new SimpleDateFormat("yyyyMMdd").format(new java.util.Date()) + ".csv"));
            if (fc.showSaveDialog(DashboardFrame.this) != JFileChooser.APPROVE_OPTION) return;
            File f = fc.getSelectedFile();
            if (!f.getName().toLowerCase().endsWith(".csv")) f = new File(f.getPath() + ".csv");
            try {
                Result r = run(sql);
                try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8))) {
                    w.write('\uFEFF'); // BOM so Excel reads UTF-8 correctly
                    w.write(csvLine(r.cols));
                    for (Object[] row : r.rows) {
                        String[] cells = new String[row.length];
                        for (int i = 0; i < row.length; i++) cells[i] = row[i] instanceof Timestamp
                                ? new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format((Timestamp) row[i]) : str(row[i]);
                        w.write(csvLine(cells));
                    }
                }
                JOptionPane.showMessageDialog(DashboardFrame.this, "Saved " + r.rows.size() + " row(s) to\n" + f.getAbsolutePath()
                        + "\n\nOpen the file with Excel.", "Export complete", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(DashboardFrame.this, "Export failed: " + ex.getMessage(),
                        "Export", JOptionPane.ERROR_MESSAGE);
            }
        }

        private String csvLine(String[] cells) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < cells.length; i++) {
                if (i > 0) sb.append(',');
                String s = cells[i] == null ? "" : cells[i];
                sb.append('"').append(s.replace("\"", "\"\"")).append('"');
            }
            return sb.append("\r\n").toString();
        }
    }
}
