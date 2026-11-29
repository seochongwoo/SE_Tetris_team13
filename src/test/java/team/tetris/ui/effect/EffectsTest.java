package team.tetris.ui.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import team.tetris.core.Position;
import team.tetris.ui.effect.BoardFrame.Burst;
import team.tetris.ui.effect.BoardFrame.Outcome;
import team.tetris.ui.render.Sprite;
import team.tetris.ui.render.TextFrame;

/** 화면 효과: 직전 프레임과 비교해 줄 삭제·공격·결과를 알아내고, 시간에 따라 조각을 움직여 그린다. */
class EffectsTest {

    private static final long MS = 1_000_000L;
    private static final BoardGeometry ONE = new BoardGeometry(1, 1, 10, 20, 31, 16);
    private static final BoardGeometry TWO = new BoardGeometry(40, 1, 10, 20, 70, 16);
    private static final Color RED = new Color(200, 40, 40);

    private final Effects effects = new Effects(3);

    private static BoardFrame playing(int lines, int pending, int height) {
        return BoardFrame.summary(lines, pending, height, Outcome.PLAYING, List::of);
    }

    /** rows줄을 가득 지우는 줄 삭제 연출이 막 시작된 프레임. */
    private static BoardFrame clearing(int lines, List<Integer> rows, long elapsed) {
        List<Burst> removed = new ArrayList<>();
        for (int y : rows) {
            for (int x = 0; x < 10; x++) {
                removed.add(new Burst(x, y, RED));
            }
        }
        return new BoardFrame(lines, 0, 3, Outcome.PLAYING, elapsed, removed, rows, List::of);
    }

    private TextFrame drawn() {
        TextFrame frame = new TextFrame(78, 25, new team.tetris.ui.render.TextStyle(Color.WHITE, Color.BLACK, false));
        effects.draw(frame);
        return frame;
    }

    private List<String> texts() {
        return drawn().sprites().stream().filter(Sprite.Text.class::isInstance).map(s -> ((Sprite.Text) s).text())
                .toList();
    }

    private long count(Class<? extends Sprite> type) {
        return drawn().sprites().stream().filter(type::isInstance).count();
    }

    @Test
    void theFirstSummaryIsOnlyRemembered() {
        effects.watch(0, ONE, clearing(4, List.of(16, 17, 18, 19), 0), null);

        assertFalse(effects.active());
        assertTrue(drawn().sprites().isEmpty());
    }

    @Test
    void aNewLineClearShattersTheRowsAfterTheWhiteFlashAndNamesTwoOrMoreLines() {
        effects.watch(0, ONE, playing(0, 0, 3), null);
        effects.watch(0, ONE, clearing(2, List.of(18, 19), 0), null);

        assertTrue(effects.particleCount() >= 60, "세 조각씩 20칸");
        assertEquals(0, count(Sprite.Square.class), "흰색 강조 동안은 아직 깨지지 않는다");
        assertEquals(List.of("DOUBLE"), texts());
        assertNotEquals(0f, drawn().shakeY(), "두 줄이면 화면이 흔들린다");

        effects.update(120 * MS);
        assertTrue(count(Sprite.Square.class) > 0);

        effects.watch(0, ONE, clearing(2, List.of(18, 19), 120 * MS), null);
        int before = effects.particleCount();
        effects.watch(0, ONE, clearing(2, List.of(18, 19), 130 * MS), null);
        assertEquals(before, effects.particleCount(), "같은 연출이 이어지면 다시 깨지지 않는다");

        effects.update(3_000 * MS);
        assertFalse(effects.active(), "잠시 뒤 모두 사라진다");
        assertTrue(drawn().sprites().isEmpty());
        assertEquals(0f, drawn().shakeX());
    }

    @Test
    void threeAndFourLinesHaveTheirOwnWordsAndOneLineHasNone() {
        effects.watch(0, ONE, playing(0, 0, 3), null);
        effects.watch(0, ONE, clearing(1, List.of(19), 0), null);
        assertTrue(texts().isEmpty());

        effects.watch(1, TWO, playing(0, 0, 3), null);
        effects.watch(1, TWO, clearing(3, List.of(17, 18, 19), 0), null);
        assertEquals(List.of("TRIPLE"), texts());

        Effects tetris = new Effects(3);
        tetris.watch(0, ONE, playing(0, 0, 3), null);
        tetris.watch(0, ONE, clearing(4, List.of(16, 17, 18, 19), 0), null);
        TextFrame first = new TextFrame(78, 25, new team.tetris.ui.render.TextStyle(Color.WHITE, Color.BLACK, false));
        tetris.draw(first);
        tetris.update(300 * MS);
        TextFrame later = new TextFrame(78, 25, new team.tetris.ui.render.TextStyle(Color.WHITE, Color.BLACK, false));
        tetris.draw(later);
        Sprite.Text a = (Sprite.Text) first.sprites().stream().filter(Sprite.Text.class::isInstance).findFirst()
                .orElseThrow();
        Sprite.Text b = (Sprite.Text) later.sprites().stream().filter(Sprite.Text.class::isInstance).findFirst()
                .orElseThrow();
        assertEquals("TETRIS!", a.text());
        assertNotEquals(a.color(), b.color(), "TETRIS!는 무지개색으로 바뀐다");
        assertTrue(a.maxWidth() > 0 && a.maxWidth() < ONE.innerWidth(), "보드 폭 안에 들어간다");
    }

    @Test
    void aBoardWithoutAnimationDetailsSparklesWhenItsLineCountRises() {
        // P2P 상대 보드: 연출 정보 없이 지운 줄 수만 늘어난다.
        effects.watch(1, TWO, playing(0, 0, 5), null);
        effects.watch(1, TWO, playing(2, 0, 3), null);

        assertTrue(effects.particleCount() > 0);
        assertEquals(List.of("DOUBLE"), texts());
    }

    @Test
    void cellsRemovedApartFromRowsBlastAShockwave() {
        // 폭탄처럼 줄과 상관없이 한 곳에서 지운 칸.
        List<Burst> loose = new ArrayList<>();
        for (int x = 3; x < 6; x++) {
            for (int y = 14; y < 17; y++) {
                loose.add(new Burst(x, y, RED));
            }
        }
        effects.watch(0, ONE, playing(0, 0, 6), null);
        effects.watch(0, ONE, new BoardFrame(0, 0, 6, Outcome.PLAYING, 0, loose, List.of(), List::of), null);

        assertEquals(1, count(Sprite.Ring.class));
        assertTrue(drawn().sprites().stream().anyMatch(s -> s instanceof Sprite.Rect r && r.thickness() == 0),
                "보드가 번쩍인다");
        assertNotEquals(0f, drawn().shakeY(), "강하게 흔들린다");
    }

    @Test
    void anAttackFliesFromTheAttackerToThePendingBoxAndBurstsThere() {
        effects.watch(1, TWO, playing(0, 0, 3), ONE);
        effects.watch(1, TWO, playing(0, 3, 3), ONE);

        List<Sprite> shot = drawn().sprites();
        Sprite.Square core = (Sprite.Square) shot.stream().filter(s -> s instanceof Sprite.Square q && q.size() < 1)
                .findFirst().orElseThrow();
        assertEquals(ONE.middleX(), core.x(), 0.01f, "공격한 보드에서 출발");

        effects.update(Effects.PROJECTILE_NANOS / 2);
        Sprite.Square middle = (Sprite.Square) drawn().sprites().stream()
                .filter(s -> s instanceof Sprite.Square q && q.size() == 0.7f).findFirst().orElseThrow();
        assertTrue(middle.x() > ONE.middleX() && middle.x() < TWO.pendingX());
        assertTrue(middle.y() < ONE.middleY(), "위로 휘어 날아간다");

        effects.update(Effects.PROJECTILE_NANOS);
        assertEquals(1, count(Sprite.Ring.class), "받을 줄 상자에 닿으면 고리");

        Effects noAttacker = new Effects(3);
        noAttacker.watch(1, TWO, playing(0, 0, 3), null);
        noAttacker.watch(1, TWO, playing(0, 3, 3), null);
        assertFalse(noAttacker.active());
    }

    @Test
    void linesRisingIntoTheBoardFlashItsBorderRed() {
        effects.watch(0, ONE, playing(0, 3, 4), TWO);
        effects.watch(0, ONE, playing(0, 0, 7), TWO);

        assertTrue(drawn().sprites().stream().anyMatch(s -> s instanceof Sprite.Rect r && r.thickness() > 0));
        assertNotEquals(0f, drawn().shakeY());
    }

    @Test
    void theWinnerGetsConfettiAndTheLoserCollapsesFromTheBottom() {
        AtomicInteger asked = new AtomicInteger();
        List<Burst> board = List.of(new Burst(0, 19, RED), new Burst(1, 19, RED), new Burst(0, 18, RED));
        BoardFrame loserPlaying = BoardFrame.summary(0, 0, 2, Outcome.PLAYING, () -> {
            asked.incrementAndGet();
            return board;
        });
        effects.watch(0, ONE, playing(0, 0, 2), TWO);
        effects.watch(1, TWO, loserPlaying, ONE);
        effects.watch(1, TWO, loserPlaying, ONE);
        assertEquals(0, asked.get(), "지기 전에는 보드 칸을 계산하지 않는다");

        effects.watch(0, ONE, BoardFrame.summary(0, 0, 2, Outcome.WON, List::of), TWO);
        assertTrue(effects.particleCount() >= 100, "꽃가루");
        int confetti = effects.particleCount();
        effects.watch(1, TWO, BoardFrame.summary(0, 0, 2, Outcome.LOST, () -> {
            asked.incrementAndGet();
            return board;
        }), ONE);
        assertEquals(1, asked.get());
        assertEquals(confetti + board.size(), effects.particleCount(), "칸마다 하나씩 무너진다");

        Effects draw = new Effects(3);
        draw.watch(0, ONE, playing(0, 0, 2), TWO);
        draw.watch(0, ONE, BoardFrame.summary(0, 0, 2, Outcome.DRAW, List::of), TWO);
        assertFalse(draw.active());
    }

    @Test
    void aHighStackPulsesRedUntilTheGameIsOver() {
        effects.watch(0, ONE, playing(0, 0, Effects.DANGER_HEIGHT - 1), null);
        assertEquals(0, count(Sprite.Rect.class));

        effects.watch(0, ONE, playing(0, 0, Effects.DANGER_HEIGHT), null);
        assertEquals(1, count(Sprite.Rect.class));
        effects.update(100 * MS);
        assertEquals(1, count(Sprite.Rect.class));
        assertFalse(effects.active(), "경고 맥박은 효과가 끝나기를 기다리지 않는다");

        effects.watch(0, ONE, BoardFrame.summary(0, 0, Effects.DANGER_HEIGHT, Outcome.LOST, List::of), null);
        effects.update(3_000 * MS);
        assertEquals(0, count(Sprite.Rect.class));
    }

    @Test
    void aHardDropLeavesOneStreakPerColumnAndDustWhereItLands() {
        List<Position> from = List.of(new Position(4, 0), new Position(5, 0), new Position(4, 1), new Position(5, 1));
        List<Position> to = List.of(new Position(4, 18), new Position(5, 18), new Position(4, 19), new Position(5, 19));
        effects.hardDrop(ONE, from, to, RED);

        assertEquals(2, count(Sprite.Rect.class), "열 두 개에 빛줄기 하나씩");
        assertEquals(6, effects.particleCount(), "착지한 맨 아래 두 칸에서 먼지");
        effects.update(Effects.DROP_TRAIL_NANOS);
        assertEquals(0, count(Sprite.Rect.class));

        Effects none = new Effects(3);
        none.hardDrop(ONE, from, List.of(), RED);
        none.hardDrop(ONE, List.of(), List.of(), RED);
        none.hardDrop(ONE, List.of(new Position(0, 19)), List.of(new Position(0, 19)), RED);
        assertEquals(0, count(none, Sprite.Rect.class), "이미 바닥이면 빛줄기가 없다");
    }

    private static long count(Effects effects, Class<? extends Sprite> type) {
        TextFrame frame = new TextFrame(78, 25, new team.tetris.ui.render.TextStyle(Color.WHITE, Color.BLACK, false));
        effects.draw(frame);
        return frame.sprites().stream().filter(type::isInstance).count();
    }

    @Test
    void particlesAreCappedSoAFrameStaysCheap() {
        effects.watch(0, ONE, playing(0, 0, 3), null);
        for (int i = 1; i <= 40; i++) {
            effects.watch(0, ONE, clearing(i * 4, List.of(16, 17, 18, 19), 0), null);
            effects.watch(0, ONE, playing(i * 4, 0, 3), null);
        }
        assertEquals(Effects.MAX_PARTICLES, effects.particleCount());
    }

    @Test
    void piecesThatFallBelowTheBoardDisappear() {
        effects.watch(0, ONE, playing(0, 0, 3), null);
        effects.watch(0, ONE, clearing(1, List.of(19), 0), null);
        for (int i = 0; i < 40; i++) {
            effects.update(16 * MS);
            for (Sprite sprite : drawn().sprites()) {
                if (sprite instanceof Sprite.Square square) {
                    assertTrue(square.y() <= ONE.innerTop() + ONE.innerHeight() + 1, "보드 아래 글자를 덮지 않는다");
                }
            }
        }
    }

    @Test
    void theSameSeedGivesTheSameEffectsAndForgottenBoardsStartAgain() {
        Effects a = new Effects(9);
        Effects b = new Effects(9);
        for (Effects e : List.of(a, b)) {
            e.watch(0, ONE, playing(0, 0, 3), null);
            e.watch(0, ONE, clearing(2, List.of(18, 19), 0), null);
            e.update(200 * MS);
        }
        assertEquals(count(a, Sprite.Square.class), count(b, Sprite.Square.class));
        TextFrame fa = new TextFrame(78, 25, new team.tetris.ui.render.TextStyle(Color.WHITE, Color.BLACK, false));
        TextFrame fb = new TextFrame(78, 25, new team.tetris.ui.render.TextStyle(Color.WHITE, Color.BLACK, false));
        a.draw(fa);
        b.draw(fb);
        assertEquals(fa.sprites(), fb.sprites());

        a.forget(0);
        int before = a.particleCount();
        a.watch(0, ONE, clearing(6, List.of(16, 17, 18, 19), 0), null);
        assertEquals(before, a.particleCount(), "잊은 보드의 첫 요약은 기억만 한다");
        assertThrows(IllegalArgumentException.class, () -> a.update(-1));
    }
}
