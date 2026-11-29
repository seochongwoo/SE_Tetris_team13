package team.tetris.performance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static team.tetris.ui.TestApplication.FRAME;

import org.junit.jupiter.api.Test;
import team.tetris.core.ActivePiece;
import team.tetris.core.TetrominoType;
import team.tetris.ui.ScreenRouter;
import team.tetris.ui.TestApplication;
import team.tetris.ui.screen.GameScreen;

/**
 * 비기능 요구사항 검증: "반복된 키 입력이 무시되지 않고 블럭이 즉시, 정확하게 반응해야 함"과
 * "플레이에 문제가 없을 정도의 성능".
 *
 * <p>시간 기준은 실행 환경 최소 사양(1.2GHz, 1GB)을 고려해 한 프레임(16ms)보다 훨씬 낮게 잡되,
 * CI 머신의 변동에 흔들리지 않을 만큼 여유를 둔다.
 */
class ResponsivenessTest {

    private static final long MAX_AVERAGE_FRAME_NANOS = 4_000_000L;

    private final TestApplication app = new TestApplication().withPieces(TetrominoType.T);
    private final ScreenRouter router = app.router();

    private GameScreen startGame() {
        router.startGame();
        return (GameScreen) router.current();
    }

    private static ActivePiece piece(GameScreen game) {
        return game.session().snapshot().engine().activePiece();
    }

    @Test
    void aKeyPressIsAppliedInTheVeryNextFrame() {
        GameScreen game = startGame();
        int x = piece(game).origin().x();

        router.keyPressed("LEFT");
        router.update(FRAME);

        assertEquals(x - 1, piece(game).origin().x());
    }

    @Test
    void rapidRepeatedKeyPressesWithinOneFrameAreNeverDropped() {
        GameScreen game = startGame();
        int x = piece(game).origin().x();

        for (int i = 0; i < 3; i++) {
            router.keyPressed("LEFT");
            router.keyReleased("LEFT");
        }
        router.update(FRAME);

        assertEquals(x - 3, piece(game).origin().x());
    }

    @Test
    void holdingAKeyKeepsMovingWithoutFurtherPresses() {
        GameScreen game = startGame();
        int y = piece(game).origin().y();

        router.keyPressed("DOWN");
        for (int frame = 0; frame < 32; frame++) {
            router.update(FRAME); // 약 0.5초
        }

        // 처음 1칸 + 170ms 뒤부터 50ms마다 반복 → 0.5초 동안 최소 7칸
        assertTrue(piece(game).origin().y() - y >= 7, "moved " + (piece(game).origin().y() - y));
    }

    @Test
    void updatingAndDrawingAFrameTakesFarLessThanTheFrameBudget() {
        startGame();
        for (int frame = 0; frame < 300; frame++) {
            router.update(FRAME);
            router.render();
        }

        int frames = 2_000;
        long start = System.nanoTime();
        for (int frame = 0; frame < frames; frame++) {
            router.update(FRAME);
            router.render();
        }
        long average = (System.nanoTime() - start) / frames;

        assertTrue(average < MAX_AVERAGE_FRAME_NANOS, "average frame took " + average + "ns");
    }

    /**
     * 효과가 가장 많은 대전 화면을 실제 Swing으로 그려, 효과가 더하는 그리기 시간이 한 프레임(16ms)보다 훨씬 작은지
     * 확인한다. 그리기 속도는 PC마다 다르므로(CI 가상 머신은 그래픽 장치가 없어 느리고 들쭉날쭉하다) 절대 시간
     * 대신 같은 PC에서 효과 없는 같은 화면과 비교하고, 여러 번 잰 것 중 가장 빠른 값을 쓴다. 효과까지 그린 한 장도
     * 요구사항의 1초 지연(6-5)보다 훨씬 짧아야 한다.
     */
    private static final long EFFECT_OVERHEAD_NANOS = 10_000_000L;
    private static final long MAX_PAINT_NANOS = 100_000_000L;

    @Test
    void aBattleFrameFullOfEffectsIsStillPaintedWithinOneFrame() {
        ScreenRouter battle = new TestApplication().router();
        battle.startBattle(team.tetris.application.model.GameMode.ITEM);
        var effects = new team.tetris.ui.effect.Effects(1);
        var one = team.tetris.ui.render.BattleRenderer.geometryOf(team.tetris.application.battle.BattlePlayer.ONE, 10, 20);
        var two = team.tetris.ui.render.BattleRenderer.geometryOf(team.tetris.application.battle.BattlePlayer.TWO, 10, 20);
        var rows = new java.util.ArrayList<team.tetris.ui.effect.BoardFrame.Burst>();
        for (int y = 16; y < 20; y++) {
            for (int x = 0; x < 10; x++) {
                rows.add(new team.tetris.ui.effect.BoardFrame.Burst(x, y, java.awt.Color.CYAN));
            }
        }
        for (int i = 0; i < 12; i++) {
            for (int id = 0; id < 2; id++) {
                var g = id == 0 ? one : two;
                effects.watch(id, g, team.tetris.ui.effect.BoardFrame.summary(i * 4, i % 3, 16,
                        team.tetris.ui.effect.BoardFrame.Outcome.PLAYING, java.util.List::of), id == 0 ? two : one);
                effects.watch(id, g, new team.tetris.ui.effect.BoardFrame(i * 4 + 4, i % 3 + 1, 16,
                        team.tetris.ui.effect.BoardFrame.Outcome.PLAYING, 0, rows, java.util.List.of(16, 17, 18, 19),
                        java.util.List::of), id == 0 ? two : one);
            }
        }
        effects.update(300_000_000L);
        var plain = battle.render();
        var frame = battle.render();
        effects.draw(frame);
        assertTrue(frame.sprites().size() > team.tetris.ui.effect.Effects.MAX_PARTICLES / 2, "효과가 가득하다");

        long withoutEffects = fastestAveragePaint(plain);
        long withEffects = fastestAveragePaint(frame);
        assertTrue(withEffects - withoutEffects < EFFECT_OVERHEAD_NANOS,
                "effects added " + (withEffects - withoutEffects) + "ns (" + withoutEffects + " -> " + withEffects + ")");
        assertTrue(withEffects < MAX_PAINT_NANOS, "paint took " + withEffects + "ns");
    }

    /** 몇 번 나눠 잰 평균 중 가장 빠른 값. 다른 작업이 끼어든 측정은 버린다. */
    private static long fastestAveragePaint(team.tetris.ui.render.TextFrame frame) {
        var panel = new team.tetris.ui.render.TextFramePanel(
                team.tetris.application.model.Settings.ScreenSize.LARGE, frame);
        panel.setSize(panel.getPreferredSize());
        var image = new java.awt.image.BufferedImage(panel.getWidth(), panel.getHeight(),
                java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < 5; i++) {
            paint(panel, image);
        }
        long fastest = Long.MAX_VALUE;
        for (int round = 0; round < 5; round++) {
            int paints = 8;
            long start = System.nanoTime();
            for (int i = 0; i < paints; i++) {
                paint(panel, image);
            }
            fastest = Math.min(fastest, (System.nanoTime() - start) / paints);
        }
        return fastest;
    }

    private static void paint(team.tetris.ui.render.TextFramePanel panel, java.awt.image.BufferedImage image) {
        var graphics = image.createGraphics();
        try {
            panel.paint(graphics);
        } finally {
            graphics.dispose();
        }
    }
}
