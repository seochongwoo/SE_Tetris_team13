package team.tetris.ui.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import team.tetris.application.model.Settings.ScreenSize;
import team.tetris.ui.render.palette.ColorPalette;

/** 글자로 적은 도트 그림과 그 그리기. */
class PixelArtTest {

    private static final PixelArt CHECK = new PixelArt(List.of("ab", "b."),
            Map.of('a', Color.RED, 'b', Color.BLUE));

    @Test
    void eachLetterIsOnePixelAndDotsAreClear() {
        assertEquals(2, CHECK.width());
        assertEquals(2, CHECK.height());
        assertEquals(Color.RED, CHECK.colorAt(0, 0));
        assertEquals(Color.BLUE, CHECK.colorAt(1, 0));
        assertNull(CHECK.colorAt(1, 1));
    }

    @Test
    void rowsMustLineUpAndEveryLetterNeedsAColor() {
        assertThrows(IllegalArgumentException.class, () -> new PixelArt(List.of(), Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new PixelArt(List.of(""), Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new PixelArt(List.of("aa", "a"), Map.of('a', Color.RED)));
        assertThrows(IllegalArgumentException.class, () -> new PixelArt(List.of("ax"), Map.of('a', Color.RED)));
    }

    @Test
    void pixelsArePaintedAsCrispSquaresAndClearOnesLeaveTheBackground() {
        TextFrame frame = TextFrame.blank(ColorPalette.standard().base());
        frame.addSprite(new Sprite.Pixels(CHECK, 10, 10, 1f, 1f));
        var panel = new TextFramePanel(ScreenSize.MEDIUM, frame);
        panel.setSize(panel.getPreferredSize());
        var image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            panel.paint(g);
        } finally {
            g.dispose();
        }
        int cellWidth = image.getWidth() / TextFrame.COLUMNS;
        int cellHeight = image.getHeight() / TextFrame.ROWS;
        int x = 10 * cellWidth;
        int y = 10 * cellHeight;
        assertEquals(Color.RED.getRGB(), image.getRGB(x + 1, y + 1));
        assertEquals(Color.BLUE.getRGB(), image.getRGB(x + cellHeight + 1, y + 1), "도트 한 칸은 행 높이만큼");
        assertEquals(Color.BLUE.getRGB(), image.getRGB(x + 1, y + cellHeight + 1));
        assertEquals(image.getRGB(0, 0) == Color.BLUE.getRGB(), false);
        int clear = image.getRGB(x + cellHeight + 1, y + cellHeight + 1);
        assertEquals(false, clear == Color.BLUE.getRGB() || clear == Color.RED.getRGB(), "투명 도트");
    }
}
