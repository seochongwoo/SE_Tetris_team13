package team.tetris.ui.screen;

import java.awt.Color;
import java.util.Arrays;
import java.util.function.Function;
import team.tetris.application.GameSnapshot;
import team.tetris.application.GameStatus;
import java.util.ArrayList;
import java.util.List;
import team.tetris.application.network.PlayerState;
import team.tetris.application.network.PlayerStates;
import team.tetris.core.ActivePiece;
import team.tetris.core.Position;
import team.tetris.core.Shape;
import team.tetris.core.rule.DropRule;
import team.tetris.ui.effect.BoardGeometry;
import team.tetris.ui.effect.Effects;
import team.tetris.ui.render.palette.ColorPalette;

/** 화면들이 같이 쓰는 효과 연결: 팔레트 색, 하드 드롭 직전 상태에서 빛줄기 계산. */
final class EffectEvents {

    private EffectEvents() {
    }

    static Function<Shape, Color> colors(ColorPalette palette) {
        return shape -> palette.blockStyle(shape).foreground();
    }

    /**
     * 하드 드롭을 적용하기 직전의 상태로 빛줄기를 띄운다. 진행 중이고 줄 삭제 연출 중이 아닐 때만 실제로 떨어지므로
     * 그때만 효과를 낸다.
     */
    static void hardDrop(Effects effects, BoardGeometry geometry, GameSnapshot before, ColorPalette palette) {
        ActivePiece active = before.engine().activePiece();
        if (active == null || before.status() != GameStatus.RUNNING || before.lineClearAnimation() != null) {
            return;
        }
        ActivePiece landing = DropRule.landingPiece(before.engine().board(), active);
        effects.hardDrop(geometry, Arrays.asList(active.cells()), Arrays.asList(landing.cells()),
                palette.blockStyle(active.shape()).foreground());
    }

    /**
     * P2P의 내 보드: 전송용 상태에는 블록 객체가 없으므로 떨어지는 칸들을 한 줄씩 내려 보며 착지 칸을 찾는다.
     * 무게추처럼 칸을 지우며 내려가는 블록도 빛줄기는 같은 방식으로 보인다.
     */
    static void hardDrop(Effects effects, BoardGeometry geometry, PlayerState before, ColorPalette palette) {
        if (before.active().isEmpty() || before.defeated()) {
            return;
        }
        List<Position> from = new ArrayList<>();
        for (var tile : before.active()) {
            from.add(new Position(tile.x(), tile.y()));
        }
        int drop = 0;
        while (fits(before, from, drop + 1)) {
            drop++;
        }
        List<Position> to = new ArrayList<>();
        for (Position cell : from) {
            to.add(cell.translate(0, drop));
        }
        var shape = PlayerStates.cell(before.active().get(0).tile()).occupiedBy();
        effects.hardDrop(geometry, from, to, palette.blockStyle(shape).foreground());
    }

    private static boolean fits(PlayerState state, List<Position> cells, int drop) {
        for (Position cell : cells) {
            int y = cell.y() + drop;
            if (y >= PlayerState.HEIGHT) {
                return false;
            }
            if (y >= 0 && state.board().get(y * PlayerState.WIDTH + cell.x()).shape()
                    != PlayerState.ShapeCode.EMPTY) {
                return false;
            }
        }
        return true;
    }
}
