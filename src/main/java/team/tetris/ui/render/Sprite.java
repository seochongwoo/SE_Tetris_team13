package team.tetris.ui.render;

import java.awt.Color;
import java.util.Objects;

/**
 * 글자 격자 위에 자유롭게 그리는 화면 효과 한 조각. 위치와 크기는 칸 단위 실수라 칸 경계에 묶이지 않는다
 * (x는 열, y는 행, 1.0 = 한 칸). 효과는 화면에만 그리며 게임 판정이나 글자 격자({@link TextFrame#text()})에는
 * 영향을 주지 않는다. {@link TextFramePanel}이 격자를 모두 그린 뒤 맨 위에 그린다.
 *
 * <p>alpha는 0(투명)~1(불투명). 0 이하인 조각은 그리지 않는다.
 */
public sealed interface Sprite {

    float alpha();

    /** 도트 하나. (x, y)는 중심, size는 한 변 길이(행 높이 기준). 파편·불꽃·꽃가루에 쓴다. */
    record Square(float x, float y, float size, Color color, float alpha) implements Sprite {
        public Square {
            Objects.requireNonNull(color, "color");
        }
    }

    /**
     * 큰 글자. (x, y)는 글자 묶음의 중심, height는 글자 높이(행 수). maxWidth(열 수)보다 넓으면 그 폭에 맞게
     * 줄인다 (0이면 제한 없음). DOUBLE·TETRIS!·카운트다운에 쓴다.
     */
    record Text(String text, float x, float y, float height, float maxWidth, Color color, float alpha)
            implements Sprite {
        public Text {
            Objects.requireNonNull(text, "text");
            Objects.requireNonNull(color, "color");
        }

        public Text(String text, float x, float y, float height, Color color, float alpha) {
            this(text, x, y, height, 0, color, alpha);
        }
    }

    /**
     * 사각형. thickness가 0이면 안을 채우고(번쩍임), 0보다 크면 그 두께(행 높이 기준)의 테두리만 그린다
     * (위험 경고·공격 받음 테두리).
     */
    record Rect(float x, float y, float width, float height, float thickness, Color color, float alpha)
            implements Sprite {
        public Rect {
            Objects.requireNonNull(color, "color");
        }
    }

    /**
     * 도트 그림. (x, y)는 왼쪽 위 모서리, pixel은 도트 한 칸의 크기(행 높이 기준). 그림은 {@link PixelArt}가 정한다.
     * 수호자 초상화에 쓴다.
     */
    record Pixels(PixelArt art, float x, float y, float pixel, float alpha) implements Sprite {
        public Pixels {
            Objects.requireNonNull(art, "art");
        }
    }

    /** 원 테두리. (x, y)는 중심, radius는 반지름(행 높이 기준). 폭탄 충격파에 쓴다. */
    record Ring(float x, float y, float radius, float thickness, Color color, float alpha) implements Sprite {
        public Ring {
            Objects.requireNonNull(color, "color");
        }
    }
}
