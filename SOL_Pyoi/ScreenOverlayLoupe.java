//ScreenOverlayLoupe デスクトップ用虫眼鏡　2026/12/8

import java.awt.MouseInfo;
import java.awt.PointerInfo;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Robot;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

public class ScreenOverlayLoupe extends JWindow {

    private static final int EDGE_MARGIN = 8;      // リサイズ判定の、枠の端からの許容幅のpxです。
    private static final int MIN_WIDTH = 180;      // ウィンドウ最小幅
    private static final int MIN_HEIGHT = 100;     // ウィンドウ最小高さ
    private static final double MIN_ZOOM = 1.0;
    private static final double MAX_ZOOM = 4.0;
    private static final double ZOOM_STEP = 0.25;
    private static final int REFRESH_INTERVAL_MS = 80;

    private enum DragMode {
        NONE,
        MOVE,
        RESIZE_RIGHT,
        RESIZE_BOTTOM,
        RESIZE_BOTTOM_RIGHT
    }

    private final Robot robot;
    private final LoupeCanvas canvas;
    private double zoom = 2.0;
    private BufferedImage capturedImage;

    private DragMode dragMode = DragMode.NONE;
    private Point dragStartScreen = null;
    private Rectangle initialBounds = null;
    private boolean capturing = false;

    public ScreenOverlayLoupe() throws Exception {
        this.robot = new Robot();
        this.canvas = new LoupeCanvas();

        setAlwaysOnTop(true);
        setLayout(new BorderLayout());

        add(createTopBar(), BorderLayout.NORTH);
        add(canvas, BorderLayout.CENTER);

        setSize(420, 180);
        setLocationRelativeTo(null);

        setupInteractions();
        setupKeyClose();

        Timer timer = new Timer(REFRESH_INTERVAL_MS, e -> captureAndRepaint());
        timer.start();
    }

    private JPanel createTopBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(new Color(35, 45, 60));

        JPanel leftPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        leftPanel.setOpaque(false);

        JButton closeButton = new JButton("×");
        closeButton.setFocusPainted(false);
        closeButton.setMargin(new Insets(0, 6, 0, 6));
        closeButton.addActionListener(e -> System.exit(0));

        JPanel rightPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
        rightPanel.setOpaque(false);
        rightPanel.add(closeButton);

        bar.add(leftPanel, BorderLayout.WEST);
        bar.add(rightPanel, BorderLayout.EAST);
        bar.setPreferredSize(new Dimension(0, 26));
        return bar;
    }

    private void setupInteractions() {
        MouseAdapter mouseListener = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)) {
                    return;
                }
                Point screenPt = e.getLocationOnScreen();
                Point windowPt = new Point(screenPt.x - getX(), screenPt.y - getY());
                dragMode = detectDragMode(windowPt);

                if (dragMode != DragMode.NONE) {
                    dragStartScreen = screenPt;
                    initialBounds = getBounds();
                    applyCursorForMode(dragMode);
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                dragMode = DragMode.NONE;
                dragStartScreen = null;
                initialBounds = null;
                Point screenPt = e.getLocationOnScreen();
                Point windowPt = new Point(screenPt.x - getX(), screenPt.y - getY());
                updateCursor(windowPt);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                if (dragMode == DragMode.NONE) {
                    setCursor(Cursor.getDefaultCursor());
                }
            }
        };

        MouseMotionAdapter motionListener = new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                if (dragMode == DragMode.NONE) {
                    Point screenPt = e.getLocationOnScreen();
                    Point windowPt = new Point(screenPt.x - getX(), screenPt.y - getY());
                    updateCursor(windowPt);
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (dragMode == DragMode.NONE || dragStartScreen == null || initialBounds == null) {
                    return;
                }

                Point currentScreen = e.getLocationOnScreen();
                int dx = currentScreen.x - dragStartScreen.x;
                int dy = currentScreen.y - dragStartScreen.y;

                switch (dragMode) {
                    case MOVE -> setLocation(initialBounds.x + dx, initialBounds.y + dy);
                    case RESIZE_RIGHT -> {
                        int newW = Math.max(MIN_WIDTH, initialBounds.width + dx);
                        setSize(newW, initialBounds.height);
                        revalidate();
                        captureAndRepaint();
                    }
                    case RESIZE_BOTTOM -> {
                        int newH = Math.max(MIN_HEIGHT, initialBounds.height + dy);
                        setSize(initialBounds.width, newH);
                        revalidate();
                        captureAndRepaint();
                    }
                    case RESIZE_BOTTOM_RIGHT -> {
                        int newW = Math.max(MIN_WIDTH, initialBounds.width + dx);
                        int newH = Math.max(MIN_HEIGHT, initialBounds.height + dy);
                        setSize(newW, newH);
                        revalidate();
                        captureAndRepaint();
                    }
                    default -> {
                    }
                }
            }
        };

        MouseWheelListener wheelListener = new MouseWheelListener() {
            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                double next = zoom - e.getPreciseWheelRotation() * ZOOM_STEP;
                next = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, next));
                next = Math.round(next * 100.0) / 100.0;
                if (next != zoom) {
                    zoom = next;
                    captureAndRepaint();
                }
            }
        };

        addMouseListener(mouseListener);
        addMouseMotionListener(motionListener);
        addMouseWheelListener(wheelListener);

        canvas.addMouseListener(mouseListener);
        canvas.addMouseMotionListener(motionListener);
        canvas.addMouseWheelListener(wheelListener);
    }

    private DragMode detectDragMode(Point windowPt) {
        int w = getWidth();
        int h = getHeight();

        boolean nearRight = Math.abs(windowPt.x - w) <= EDGE_MARGIN
                && windowPt.y >= -EDGE_MARGIN && windowPt.y <= h + EDGE_MARGIN;
        boolean nearBottom = Math.abs(windowPt.y - h) <= EDGE_MARGIN
                && windowPt.x >= -EDGE_MARGIN && windowPt.x <= w + EDGE_MARGIN;

        if (nearRight && nearBottom) {
            return DragMode.RESIZE_BOTTOM_RIGHT;
        }
        if (nearRight) {
            return DragMode.RESIZE_RIGHT;
        }
        if (nearBottom) {
            return DragMode.RESIZE_BOTTOM;
        }
        if (windowPt.x >= 0 && windowPt.x <= w && windowPt.y >= 0 && windowPt.y <= h) {
            return DragMode.MOVE;
        }
        return DragMode.NONE;
    }

    private void updateCursor(Point windowPt) {
        applyCursorForMode(detectDragMode(windowPt));
    }

    private void applyCursorForMode(DragMode mode) {
        switch (mode) {
            case RESIZE_BOTTOM_RIGHT -> setCursor(Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR));
            case RESIZE_RIGHT -> setCursor(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR));
            case RESIZE_BOTTOM -> setCursor(Cursor.getPredefinedCursor(Cursor.S_RESIZE_CURSOR));
            case MOVE -> setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
            default -> setCursor(Cursor.getDefaultCursor());
        }
    }

    private void setupKeyClose() {
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    System.exit(0);
                }
            }
        });
    }

    /**
     * 現在の画面（GraphicsConfiguration）から、 DPIのスケール倍率を取得します。12/7この辺調整した
     */
    private double[] getScreenScale() {
        GraphicsConfiguration gc = getGraphicsConfiguration();
        if (gc == null) {
            gc = canvas.getGraphicsConfiguration();
        }
        if (gc != null) {
            AffineTransform tx = gc.getDefaultTransform();
            double sx = tx.getScaleX() > 0 ? tx.getScaleX() : 1.0;
            double sy = tx.getScaleY() > 0 ? tx.getScaleY() : 1.0;
            return new double[]{sx, sy};
        }
        return new double[]{1.0, 1.0};
    }


private void captureAndRepaint() {
    if (!isDisplayable() || !isVisible() || capturing) {
        return;
    }

    int viewW = canvas.getWidth();
    int viewH = canvas.getHeight();

    if (viewW <= 0 || viewH <= 0) {
        return;
    }

    capturing = true;

    try {
        PointerInfo pointer = MouseInfo.getPointerInfo();

        if (pointer == null) {
            return;
        }

        Point mouse = pointer.getLocation();

       　　　　　　　　　　　　　　　　　　 // マウスが拡大窓の上にある場合は更新しない（12/7変更）
        if (getBounds().contains(mouse)) {
            return;
        }

       　　　　　　　　　　　　　　　　　　 // マウスが存在するディスプレイの範囲（テスト時変だったので追加）
        Rectangle screen = pointer.getDevice()
                .getDefaultConfiguration().getBounds();

        int srcW = Math.max(1,
                (int) Math.round(viewW / zoom));

        int srcH = Math.max(1,
                (int) Math.round(viewH / zoom));

        　　　　　　　　　　　　　　　　　// 画面より大きい取得範囲を防止（12/7追加）
        srcW = Math.min(srcW, screen.width);
        srcH = Math.min(srcH, screen.height);

       　　　　　　　　　　　　　　　　　　 // マウスカーソルを中心に取得
        int capX = mouse.x - srcW / 2;
        int capY = mouse.y - srcH / 2;

       　　　　　　　　　　　　　　　　　　 // 画面端の補正（特に画面の下半分使いにくいので）
        capX = Math.max(screen.x,
                Math.min(capX,
                screen.x + screen.width - srcW));

        capY = Math.max(screen.y,
                Math.min(capY,
                screen.y + screen.height - srcH));

        Rectangle captureRect =
                new Rectangle(capX, capY, srcW, srcH);

       　　　　　　　　　　　　　　　　　　 // 拡大窓自身の映り込みを防止（枠とか黒いのは以後消えた）
        if (captureRect.intersects(getBounds())) {
            return;
        }

        capturedImage =
                robot.createScreenCapture(captureRect);

        canvas.repaint();

    } catch (Exception e) {
        e.printStackTrace();

    } finally {
        capturing = false;
    }
}

    private class LoupeCanvas extends JPanel {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                g2.setColor(new Color(250, 250, 250));
                g2.fillRect(0, 0, getWidth(), getHeight());

                if (capturedImage != null) {
                    　　　　　　　　　　　　　　　// 描画側は、Swingのやつにフィットさせる
                    g2.drawImage(capturedImage, 0, 0, getWidth(), getHeight(), null);
                }

               　　　　 // 枠線はここ
                g2.setColor(new Color(30, 110, 210));
                g2.setStroke(new BasicStroke(2.0f));
                g2.drawRect(1, 1, getWidth() - 2, getHeight() - 2);

               　　　　　　　 // 右下にリサイズ目安の小さい線を描きます。
                g2.setStroke(new BasicStroke(1.5f));
                int gx = getWidth() - 6;
                int gy = getHeight() - 6;
                g2.drawLine(gx - 8, gy, gx, gy - 8);
                g2.drawLine(gx - 4, gy, gx, gy - 4);

               　　　　　　　　　　 //ここで、左下に拡大率を表示させてます。
                String badge = String.format("%.2fx", zoom);
                g2.setFont(new Font("SansSerif", Font.BOLD, 12));
                g2.setColor(new Color(0, 0, 0, 170));
                g2.fillRoundRect(6, getHeight() - 24, 52, 18, 6, 6);
                g2.setColor(Color.WHITE);
                g2.drawString(badge, 14, getHeight() - 11);
            } finally {
                g2.dispose();
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                ScreenOverlayLoupe loupe = new ScreenOverlayLoupe();
                loupe.setVisible(true);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }
}
