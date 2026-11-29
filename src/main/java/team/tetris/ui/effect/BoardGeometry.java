package team.tetris.ui.effect;

/**
 * 보드 하나가 화면 격자의 어디에 그려지는지. 효과는 칸 단위 실수 좌표(열, 행)로 위치를 잡는다.
 * 보드 칸 하나는 글자 두 칸 폭이다 ({@link team.tetris.ui.render.BoardPainter#CELL_WIDTH}).
 *
 * @param left     보드 테두리의 왼쪽 열
 * @param top      보드 테두리의 위쪽 행
 * @param width    보드 칸 수 (가로)
 * @param height   보드 줄 수 (세로)
 * @param pendingX 공격 줄이 도착하는 곳(받을 줄 상자)의 중심 열. 받을 줄 상자가 없으면 보드 중심
 * @param pendingY 그 중심 행
 */
public record BoardGeometry(int left, int top, int width, int height, float pendingX, float pendingY) {

    public static final int CELL_WIDTH = 2;

    public BoardGeometry {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Board size must be positive");
        }
    }

    /** 받을 줄 상자가 없는 보드 (1인 게임). 공격 도착 지점은 보드 중심이다. */
    public static BoardGeometry of(int left, int top, int width, int height) {
        return new BoardGeometry(left, top, width, height, left + 1 + width * CELL_WIDTH / 2f,
                top + 1 + height / 2f);
    }

    /** 보드 칸 x의 중심 열. */
    public float centerX(int x) {
        return left + 1 + x * CELL_WIDTH + CELL_WIDTH / 2f;
    }

    /** 보드 칸 y의 중심 행. */
    public float centerY(int y) {
        return top + 1 + y + 0.5f;
    }

    /** 보드 안쪽(테두리 제외)의 왼쪽 열. */
    public float innerLeft() {
        return left + 1;
    }

    public float innerTop() {
        return top + 1;
    }

    public float innerWidth() {
        return width * CELL_WIDTH;
    }

    public float innerHeight() {
        return height;
    }

    public float middleX() {
        return innerLeft() + innerWidth() / 2f;
    }

    public float middleY() {
        return innerTop() + innerHeight() / 2f;
    }
}
