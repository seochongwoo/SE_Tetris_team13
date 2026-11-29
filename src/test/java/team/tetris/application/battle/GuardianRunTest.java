package team.tetris.application.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import team.tetris.application.model.GameMode;

/** 「대성당 수호자 도전」의 단계 구성과 진행. */
class GuardianRunTest {

    @Test
    void fiveGuardiansGetFasterAndMoreAccurateWithinTheAllowedInterval() {
        List<GuardianStage> stages = GuardianStage.ALL;
        assertEquals(5, stages.size());
        for (int i = 0; i < stages.size(); i++) {
            GuardianStage stage = stages.get(i);
            assertEquals(i + 1, stage.number());
            assertTrue(stage.intervalNanos() >= 500_000_000L && stage.intervalNanos() <= 1_000_000_000L,
                    "도전 과제 CH-1의 0.5~1초");
            assertTrue(team.tetris.ui.render.TextFrame.displayWidth(stage.description()) <= 38, stage.name());
            assertTrue(team.tetris.ui.render.TextFrame.displayWidth(stage.shortName()) <= 6, stage.name());
            if (i > 0) {
                GuardianStage before = stages.get(i - 1);
                assertTrue(stage.intervalNanos() <= before.intervalNanos());
                assertTrue(stage.mistakeRate() <= before.mistakeRate());
            }
        }
        assertTrue(stages.get(3).lookAhead() && stages.get(4).lookAhead());
        assertTrue(stages.get(4).skillNanos() > 0, "마지막 수호자만 심판의 종");
        assertEquals(0, stages.subList(0, 4).stream().mapToLong(GuardianStage::skillNanos).sum());
        assertEquals(GameMode.ITEM, stages.get(2).mode());
        assertTrue(stages.get(0).computer().mistakeRate() > 0);
        assertTrue(stages.get(4).computer().looksAhead());
    }

    @Test
    void traitsDescribeTheGuardianAndTheLastOneAlsoItsBell() {
        assertEquals(List.of("1초마다 입력", "자주 실수", "지금 블록만 봄", "일반 대전"), GuardianStage.ALL.get(0).traits());
        assertEquals("가끔 실수", GuardianStage.ALL.get(2).traits().get(1));
        List<String> last = GuardianStage.ALL.get(4).traits();
        assertEquals(List.of("0.5초마다 입력", "실수 없음", "NEXT까지 읽음", "아이템 대전", "심판의 종: 30초마다 공격 1줄"),
                last);
    }

    @Test
    void invalidStagesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new GuardianStage(1, "a", "a", "d", GameMode.NORMAL,
                400_000_000L, 0, 1, false, 0));
        assertThrows(IllegalArgumentException.class, () -> new GuardianStage(1, "a", "a", "d", GameMode.NORMAL,
                1_100_000_000L, 0, 1, false, 0));
        assertThrows(IllegalArgumentException.class, () -> new GuardianStage(0, "a", "a", "d", GameMode.NORMAL,
                600_000_000L, 0, 1, false, 0));
        assertThrows(IllegalArgumentException.class, () -> new GuardianStage(1, "a", "a", "d", GameMode.NORMAL,
                600_000_000L, 0, 1, false, -1));
        assertThrows(IllegalArgumentException.class, () -> new GuardianRun(List.of()));
    }

    @Test
    void winningMovesOnLosingStaysAndTheLastWinClearsTheRun() {
        GuardianRun run = new GuardianRun();
        assertEquals(GuardianStage.ALL.get(0), run.stage());
        assertEquals(0, run.defeated());

        run.start();
        run.addPlayTime(5_000_000_000L);
        run.start(); // 졌다가 다시 도전
        assertEquals(0, run.defeated());
        assertEquals(2, run.attempts());

        for (int i = 0; i < 4; i++) {
            run.win();
            run.start();
        }
        assertTrue(run.lastStage());
        assertFalse(run.cleared());
        assertEquals(4, run.defeated());
        run.addPlayTime(1_000_000_000L);
        run.win();

        assertTrue(run.cleared());
        assertEquals(5, run.defeated());
        assertEquals(GuardianStage.ALL.get(4), run.stage(), "클리어한 뒤에도 마지막 수호자를 가리킨다");
        assertEquals(6_000_000_000L, run.playNanos());
        assertEquals(6, run.attempts());
        assertThrows(IllegalStateException.class, run::win);
        assertThrows(IllegalStateException.class, run::start);
        assertThrows(IllegalArgumentException.class, () -> run.addPlayTime(-1));
    }
}
