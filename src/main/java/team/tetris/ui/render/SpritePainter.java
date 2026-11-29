package team.tetris.ui.render;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * {@link Sprite} 효과 조각을 Swing 그래픽에 그린다. 도트 느낌이 나도록 도트와 사각형은 픽셀 경계에 맞춰 그리고,
 * 큰 글자는 굵은 글꼴의 외곽선에 어두운 테두리를 둘러 어떤 배경 위에서도 읽히게 한다.
 */
final class SpritePainter {

    private static final Color OUTLINE = new Color(10, 10, 24);

    private SpritePainter() {
    }

    static void paint(Graphics2D g, List<Sprite> sprites, int cellWidth, int cellHeight, Font bold) {
        if (sprites.isEmpty()) {
            return;
        }
        Composite original = g.getComposite();
        try {
            for (Sprite sprite : sprites) {
                float alpha = Math.min(1f, sprite.alpha());
                if (alpha <= 0f) {
                    continue;
                }
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
                switch (sprite) {
                    case Sprite.Square s -> square(g, s, cellWidth, cellHeight);
                    case Sprite.Rect r -> rect(g, r, cellWidth, cellHeight);
                    case Sprite.Ring r -> ring(g, r, cellWidth, cellHeight);
                    case Sprite.Text t -> text(g, t, cellWidth, cellHeight, bold);
                    case Sprite.Pixels p -> pixels(g, p, cellWidth, cellHeight);
                }
            }
        } finally {
            g.setComposite(original);
        }
    }

    private static void square(Graphics2D g, Sprite.Square s, int cellWidth, int cellHeight) {
        int size = Math.max(1, Math.round(s.size() * cellHeight));
        int x = Math.round(s.x() * cellWidth - size / 2f);
        int y = Math.round(s.y() * cellHeight - size / 2f);
        g.setColor(s.color());
        g.fillRect(x, y, size, size);
    }

    /** 도트 한 칸을 화면 픽셀 정수 크기의 정사각형으로 칠해 경계가 흐려지지 않게 한다. */
    private static void pixels(Graphics2D g, Sprite.Pixels p, int cellWidth, int cellHeight) {
        int size = Math.max(1, Math.round(p.pixel() * cellHeight));
        int left = Math.round(p.x() * cellWidth);
        int top = Math.round(p.y() * cellHeight);
        PixelArt art = p.art();
        for (int y = 0; y < art.height(); y++) {
            for (int x = 0; x < art.width(); x++) {
                Color color = art.colorAt(x, y);
                if (color != null) {
                    g.setColor(color);
                    g.fillRect(left + x * size, top + y * size, size, size);
                }
            }
        }
    }

    private static void rect(Graphics2D g, Sprite.Rect r, int cellWidth, int cellHeight) {
        int x = Math.round(r.x() * cellWidth);
        int y = Math.round(r.y() * cellHeight);
        int w = Math.round(r.width() * cellWidth);
        int h = Math.round(r.height() * cellHeight);
        g.setColor(r.color());
        if (r.thickness() <= 0f) {
            g.fillRect(x, y, w, h);
            return;
        }
        int t = Math.max(1, Math.round(r.thickness() * cellHeight));
        g.fillRect(x, y, w, t);
        g.fillRect(x, y + h - t, w, t);
        g.fillRect(x, y + t, t, h - 2 * t);
        g.fillRect(x + w - t, y + t, t, h - 2 * t);
    }

    private static void ring(Graphics2D g, Sprite.Ring r, int cellWidth, int cellHeight) {
        float radius = r.radius() * cellHeight;
        float cx = r.x() * cellWidth;
        float cy = r.y() * cellHeight;
        g.setColor(r.color());
        g.setStroke(new BasicStroke(Math.max(1f, r.thickness() * cellHeight)));
        g.draw(new Ellipse2D.Float(cx - radius, cy - radius, 2 * radius, 2 * radius));
    }

    private static void text(Graphics2D g, Sprite.Text t, int cellWidth, int cellHeight, Font bold) {
        Object hint = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        try {
            TextLayout layout = new TextLayout(t.text(), bold, g.getFontRenderContext());
            Rectangle2D bounds = layout.getBounds();
            double scale = t.height() * cellHeight / Math.max(1.0, bounds.getHeight());
            if (t.maxWidth() > 0) {
                scale = Math.min(scale, t.maxWidth() * cellWidth / Math.max(1.0, bounds.getWidth()));
            }
            double cx = t.x() * cellWidth;
            double cy = t.y() * cellHeight;
            AffineTransform place = new AffineTransform();
            place.translate(cx - bounds.getCenterX() * scale, cy - bounds.getCenterY() * scale);
            place.scale(scale, scale);
            Shape outline = place.createTransformedShape(layout.getOutline(null));
            g.setColor(OUTLINE);
            g.setStroke(new BasicStroke((float) Math.max(2.0, bounds.getHeight() * scale / 8), BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND));
            g.draw(outline);
            g.setColor(t.color());
            g.fill(outline);
        } finally {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, hint);
        }
    }
}
