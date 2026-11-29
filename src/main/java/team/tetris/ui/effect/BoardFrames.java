package team.tetris.ui.effect;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import team.tetris.application.GameSnapshot;
import team.tetris.application.LineClearAnimation;
import team.tetris.application.network.PlayerState;
import team.tetris.application.network.PlayerStates;
import team.tetris.core.Cell;
import team.tetris.core.Shape;
import team.tetris.core.result.ClearedRow;
import team.tetris.core.result.RemovedCell;
import team.tetris.ui.effect.BoardFrame.Burst;
import team.tetris.ui.effect.BoardFrame.Outcome;

/** 화면이 가진 상태(1인·로컬 대전의 {@link GameSnapshot}, P2P의 {@link PlayerState})를 효과용 요약으로 바꾼다. */
public final class BoardFrames {

    private BoardFrames() {
    }

    /**
     * @param pending 받을 줄 수 (받을 줄이 없는 1인 게임은 0)
     * @param colors  블록 모양의 색 (팔레트)
     */
    public static BoardFrame of(GameSnapshot snapshot, int pending, Outcome outcome, Function<Shape, Color> colors) {
        Cell[][] board = snapshot.engine().board();
        LineClearAnimation animation = snapshot.lineClearAnimation();
        List<Burst> removed = new ArrayList<>();
        List<Integer> rows = new ArrayList<>();
        if (animation != null) {
            for (ClearedRow row : animation.rows()) {
                rows.add(row.rowIndex());
                for (int x = 0; x < row.cells().size(); x++) {
                    Cell cell = row.cells().get(x);
                    if (!cell.isEmpty()) {
                        removed.add(new Burst(x, row.rowIndex(), colors.apply(cell.occupiedBy())));
                    }
                }
            }
            for (RemovedCell cell : animation.removedCells()) {
                if (!rows.contains(cell.position().y()) && cell.position().y() >= 0) {
                    removed.add(new Burst(cell.position().x(), cell.position().y(),
                            colors.apply(cell.cell().occupiedBy())));
                }
            }
        }
        return new BoardFrame(snapshot.clearedLines(), pending, stackHeight(board), outcome,
                animation == null ? -1 : animation.elapsedNanos(), removed, rows, () -> cells(board, colors));
    }

    /** P2P 보드. 줄 삭제 연출 정보는 전송하지 않으므로 숫자만 비교한다. */
    public static BoardFrame of(PlayerState state, Outcome outcome, Function<Shape, Color> colors) {
        Cell[][] board = new Cell[PlayerState.HEIGHT][PlayerState.WIDTH];
        for (int y = 0; y < PlayerState.HEIGHT; y++) {
            for (int x = 0; x < PlayerState.WIDTH; x++) {
                board[y][x] = PlayerStates.cell(state.board().get(y * PlayerState.WIDTH + x));
            }
        }
        return BoardFrame.summary(state.clearedLines(), state.pendingRows().size(), stackHeight(board), outcome,
                () -> cells(board, colors));
    }

    /** 가장 높이 쌓인 칸의 높이 (바닥이 0, 빈 보드는 0). */
    static int stackHeight(Cell[][] board) {
        for (int y = 0; y < board.length; y++) {
            for (Cell cell : board[y]) {
                if (!cell.isEmpty()) {
                    return board.length - y;
                }
            }
        }
        return 0;
    }

    private static List<Burst> cells(Cell[][] board, Function<Shape, Color> colors) {
        List<Burst> cells = new ArrayList<>();
        for (int y = 0; y < board.length; y++) {
            for (int x = 0; x < board[y].length; x++) {
                if (!board[y][x].isEmpty()) {
                    cells.add(new Burst(x, y, colors.apply(board[y][x].occupiedBy())));
                }
            }
        }
        return cells;
    }
}
