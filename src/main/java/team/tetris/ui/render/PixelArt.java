package team.tetris.ui.render;

import java.awt.Color;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 글자로 적은 작은 도트 그림. 한 줄이 그림의 한 행이고, 글자 하나가 도트 하나다. '.'은 투명이고 나머지 글자는
 * palette의 색이다. 외부 이미지 파일 없이 코드 안에 그림을 둔다 (시작 메뉴의 도트 로고와 같은 방식).
 */
public record PixelArt(List<String> rows, Map<Character, Color> palette) {

    public static final char CLEAR = '.';

    public PixelArt {
        rows = List.copyOf(rows);
        palette = Map.copyOf(palette);
        if (rows.isEmpty() || rows.get(0).isEmpty()) {
            throw new IllegalArgumentException("Pixel art needs at least one pixel");
        }
        int width = rows.get(0).length();
        for (String row : rows) {
            if (row.length() != width) {
                throw new IllegalArgumentException("Every row must be " + width + " pixels wide: " + row);
            }
            for (char c : row.toCharArray()) {
                if (c != CLEAR && !palette.containsKey(c)) {
                    throw new IllegalArgumentException("No color for '" + c + "'");
                }
            }
        }
    }

    public int width() {
        return rows.get(0).length();
    }

    public int height() {
        return rows.size();
    }

    /** (x, y) 도트의 색. 투명이면 null. */
    public Color colorAt(int x, int y) {
        char c = rows.get(y).charAt(x);
        return c == CLEAR ? null : Objects.requireNonNull(palette.get(c));
    }
}
