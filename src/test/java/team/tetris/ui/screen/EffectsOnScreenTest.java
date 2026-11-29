package team.tetris.ui.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import team.tetris.application.GameCommand;
import team.tetris.application.battle.BattlePlayer;
import team.tetris.application.model.GameMode;
import team.tetris.core.TetrominoType;
import team.tetris.ui.ScreenRouter;
import team.tetris.ui.TestApplication;
import team.tetris.ui.effect.Countdown;
import team.tetris.ui.render.Sprite;
import team.tetris.ui.render.TextFrame;

/** 화면 효과가 실제 게임 화면에 연결되는지: 1인 게임, 로컬 대전(카운트다운 포함). */
class EffectsOnScreenTest {

    private static final long FRAME = TestApplication.FRAME;

    private static List<String> texts(TextFrame frame) {
        return frame.sprites().stream().filter(Sprite.Text.class::isInstance).map(s -> ((Sprite.Text) s).text())
                .toList();
    }

    private static void press(ScreenRouter router, String key, int times) {
        for (int i = 0; i < times; i++) {
            TestApplication.tap(router, key);
            router.update(FRAME);
        }
    }

    /** O 블록 다섯 개를 왼쪽부터 나란히 놓아 두 줄을 지운다. left·right·drop은 그 사람의 키. */
    private static void clearTwoLines(ScreenRouter router, String left, String right, String drop) {
        for (int shift : new int[] {-4, -2, 0, 2, 4}) {
            press(router, shift < 0 ? left : right, Math.abs(shift));
            press(router, drop, 1);
        }
    }

    @Test
    void aSinglePlayerHardDropLeavesAStreakAndTwoLinesShatterWithDouble() {
        ScreenRouter router = new TestApplication().withPieces(TetrominoType.O).router();
        router.startGame();
        GameScreen game = assertInstanceOf(GameScreen.class, router.current());

        TestApplication.tap(router, "SPACE");
        router.update(FRAME);
        assertTrue(router.render().sprites().stream().anyMatch(s -> s instanceof Sprite.Rect r && r.height() > 10),
                "출발 칸에서 착지 칸까지 빛줄기");

        press(router, "LEFT", 4);
        press(router, "SPACE", 1);
        for (int shift : new int[] {-2, 2, 4}) {
            press(router, shift < 0 ? "LEFT" : "RIGHT", Math.abs(shift));
            press(router, "SPACE", 1);
        }
        // 첫 블록은 가운데(0)에 놓았으므로 왼쪽 끝부터 다섯 자리가 모두 채워졌다.
        assertEquals(2, game.session().snapshot().clearedLines());
        TextFrame frame = router.render();
        assertTrue(texts(frame).contains("DOUBLE"), texts(frame).toString());
        router.update(100_000_000L);
        assertTrue(game.effects().particleCount() >= 60, "지운 20칸이 조각으로 깨진다");
        assertTrue(router.render().sprites().stream().anyMatch(Sprite.Square.class::isInstance));
    }

    @Test
    void pausingHidesAndFreezesTheEffects() {
        ScreenRouter router = new TestApplication().withPieces(TetrominoType.O).router();
        router.startGame();
        GameScreen game = (GameScreen) router.current();
        press(router, "SPACE", 1);
        int particles = game.effects().particleCount();
        press(router, "P", 1);
        assertTrue(router.render().sprites().isEmpty(), "일시정지 메뉴를 가리지 않는다");
        router.update(2_000_000_000L);
        assertEquals(particles, game.effects().particleCount());
    }

    @Test
    void toppingOutCollapsesTheBoard() {
        ScreenRouter router = new TestApplication().withPieces(TetrominoType.O).router();
        router.startGame();
        GameScreen game = (GameScreen) router.current();
        for (int i = 0; i < 40 && game.session().result().isEmpty(); i++) {
            press(router, "SPACE", 1);
        }
        assertTrue(game.session().result().isPresent());
        assertTrue(game.effects().particleCount() > 10, "쌓인 칸이 무너진다");
    }

    @Test
    void aBattleCountsDownBeforeAnyoneCanPlay() {
        ScreenRouter router = new TestApplication().router();
        router.setBattleCountdownNanos(Countdown.DEFAULT_NANOS);
        router.startBattle(GameMode.NORMAL);
        BattleScreen battle = assertInstanceOf(BattleScreen.class, router.current());
        var start = battle.session().snapshot().one().engine().activePiece();

        assertTrue(battle.countingDown());
        assertEquals(List.of("3"), texts(router.render()));
        press(router, "A", 1);
        for (int i = 0; i < 60; i++) {
            router.update(FRAME);
        }
        assertTrue(battle.countingDown());
        assertEquals(start, battle.session().snapshot().one().engine().activePiece(), "중력도 키도 멈춰 있다");
        assertTrue(texts(router.render()).contains("1") || texts(router.render()).contains("2"));

        for (int i = 0; i < 200 && battle.countingDown(); i++) {
            router.update(FRAME);
        }
        assertFalse(battle.countingDown());
        assertEquals(List.of("GO!"), texts(router.render()));
        int x = battle.session().snapshot().one().engine().activePiece().origin().x();
        press(router, "A", 1);
        assertEquals(x - 1, battle.session().snapshot().one().engine().activePiece().origin().x());
    }

    @Test
    void aComputerWaitsForTheCountdownToo() {
        ScreenRouter router = new TestApplication().router();
        router.setBattleCountdownNanos(Countdown.DEFAULT_NANOS);
        router.startComputerBattle(GameMode.NORMAL, BattlePlayer.ONE);
        BattleScreen battle = (BattleScreen) router.current();
        var start = battle.session().snapshot().two().engine().activePiece();
        for (int i = 0; i < 100; i++) {
            router.update(FRAME);
        }
        assertEquals(start, battle.session().snapshot().two().engine().activePiece());
    }

    @Test
    void anAttackFliesAcrossTheScreenAndTheWinnerGetsConfetti() {
        ScreenRouter router = new TestApplication().withPieces(TetrominoType.O).router();
        router.startBattle(GameMode.NORMAL);
        BattleScreen battle = (BattleScreen) router.current();
        String left = battle.keys().keyFor(BattlePlayer.ONE, GameCommand.MOVE_LEFT);
        String right = battle.keys().keyFor(BattlePlayer.ONE, GameCommand.MOVE_RIGHT);
        String drop = battle.keys().keyFor(BattlePlayer.ONE, GameCommand.HARD_DROP);

        clearTwoLines(router, left, right, drop);
        router.update(FRAME);

        assertEquals(2, battle.session().snapshot().pendingFor(BattlePlayer.TWO).size());
        TextFrame frame = router.render();
        assertTrue(texts(frame).contains("DOUBLE"));
        assertTrue(frame.sprites().stream().anyMatch(s -> s instanceof Sprite.Square q && q.size() == 0.7f),
                "공격 구슬");

        press(router, battle.keys().pauseKey(), 1);
        press(router, "DOWN", 2);
        press(router, "ENTER", 1); // 2P 기권
        assertTrue(battle.session().result().isPresent());
        router.update(FRAME);
        assertTrue(battle.effects().particleCount() > 100, "이긴 1P에 꽃가루");
        assertFalse(router.render().sprites().isEmpty(), "결과 화면에도 효과가 보인다");
    }
}
