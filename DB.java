import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import javax.swing.ImageIcon;
import javax.swing.UIManager;

/**
 * Central place for database settings and small shared helpers.
 * Edit URL / USER / PASS below to match your MySQL setup.
 */
public final class DB {

    // ====== EDIT THESE IF NEEDED ======
    public static final String URL  = "jdbc:mysql://localhost:3306/deihs_lab_inventory?useSSL=false&serverTimezone=Asia/Manila";
    public static final String USER = "root";
    public static final String PASS = "";
    // ==================================

    public static final String LOGO_PATH = "assets/school_logo.png";

    private DB() {}

    /** Opens a new connection. Caller must close it (use try-with-resources). */
    public static Connection getConnection() throws SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException ignored) {
            // JDBC 4+ drivers auto-register; if the jar is missing, getConnection will report it.
        }
        return DriverManager.getConnection(URL, USER, PASS);
    }

    /** Escapes text for safe insertion into HTML. Null becomes an empty string. */
    public static String esc(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&':  sb.append("&amp;");  break;
                case '<':  sb.append("&lt;");   break;
                case '>':  sb.append("&gt;");   break;
                case '"':  sb.append("&quot;"); break;
                case '\'': sb.append("&#39;");  break;
                default:   sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Uses FlatLightLaf if its jar is on the classpath; otherwise keeps standard Swing. */
    public static void setupLookAndFeel() {
        try {
            Class.forName("com.formdev.flatlaf.FlatLightLaf");
            UIManager.setLookAndFeel("com.formdev.flatlaf.FlatLightLaf");
        } catch (Throwable ignored) {
            // FlatLaf not available: standard Swing look and feel is used.
        }
    }

    /**
     * Loads assets/school_logo.png scaled to fit inside a size x size box (aspect ratio kept).
     * If the file is missing or unreadable, returns a simple drawn placeholder badge.
     */
    public static ImageIcon loadLogo(int size) {
        try {
            File f = new File(LOGO_PATH);
            if (f.isFile()) {
                ImageIcon raw = new ImageIcon(f.getPath());
                int w = raw.getIconWidth(), h = raw.getIconHeight();
                if (w > 0 && h > 0) {
                    double scale = Math.min((double) size / w, (double) size / h);
                    int nw = Math.max(1, (int) Math.round(w * scale));
                    int nh = Math.max(1, (int) Math.round(h * scale));
                    return new ImageIcon(raw.getImage().getScaledInstance(nw, nh, Image.SCALE_SMOOTH));
                }
            }
        } catch (Exception ignored) {
            // fall through to placeholder
        }
        return placeholderLogo(size);
    }

    private static ImageIcon placeholderLogo(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x1F4E79));
        g.fillOval(1, 1, size - 2, size - 2);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, Math.max(10, size / 4)));
        String t = "DEIHS";
        int tw = g.getFontMetrics().stringWidth(t);
        int th = g.getFontMetrics().getAscent();
        g.drawString(t, (size - tw) / 2, (size + th) / 2 - 2);
        g.dispose();
        return new ImageIcon(img);
    }
}
