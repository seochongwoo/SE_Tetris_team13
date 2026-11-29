package team.tetris.ui.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import team.tetris.application.GameCommand;
import team.tetris.application.battle.BattlePlayer;
import team.tetris.application.battle.BattleStatus;
import team.tetris.application.battle.GuardianRun;
import team.tetris.application.battle.GuardianStage;
import team.tetris.application.battle.LocalBattleSession;
import team.tetris.application.model.GameMode;
import team.tetris.core.AttackBlock;
import team.tetris.core.Cell;
import team.tetris.ui.ScreenRouter;
import team.tetris.ui.TestApplication;
import team.tetris.ui.input.KeyNames;
import team.tetris.ui.render.BattleRenderer;
import team.tetris.ui.render.Sprite;

/** 「대성당 수호자 도전」: 소개 화면 → 수호자와 대전 → 이기면 다음, 지면 다시 → 다섯을 이기면 클리어. */
class GuardianChallengeTest {

    private static final long FRAME = TestApplication.FRAME;

    private final TestApplication app = new TestApplication();
    private final ScreenRouter router = app.router();

    private void tap(String key) {
        TestApplication.tap(router, key);
        router.update(FRAME);
    }

    private BattleScreen battle() {
        return assertInstanceOf(BattleScreen.class, router.current());
    }

    private GuardianScreen intro() {
        return assertInstanceOf(GuardianScreen.class, router.current());
    }

    /** 수호자가 기권하게 해 사람이 이긴 결과를 만들고, 결과 입력 대기를 넘긴다. */
    private void beatGuardian() {
        battle().session().handle(BattlePlayer.TWO, GameCommand.QUIT_GAME);
        router.update(FRAME);
        router.update(BattleScreen.RESULT_INPUT_DELAY_NANOS);
    }

    @Test
    void theComputerBattleMenuLeadsToTheFirstGuardiansIntroduction() {
        router.showComputerModes();
        int index = router.computerModeItems().stream().map(item -> item.label()).toList().indexOf("수호자 도전");
        assertEquals(2, index, "일반·아이템 다음");
        for (int i = 0; i < index; i++) {
            tap(KeyNames.DOWN);
        }
        tap(KeyNames.ENTER);

        GuardianScreen screen = intro();
        String text = router.render().text();
        assertTrue(text.contains("대성당 수호자 도전") && text.contains("제 1 관문") && text.contains("견습 수도사"), text);
        assertTrue(text.contains("· 1초마다 입력") && text.contains("· 자주 실수"), text);
        assertTrue(text.contains("Enter 도전 시작 · Esc 메뉴로"));
        assertEquals(0, screen.run().attempts());
        // 창 다섯 개: 지금 단계의 창은 깜빡인다.
        assertTrue(router.render().sprites().stream().filter(Sprite.Rect.class::isInstance).count() >= 25);

        tap("X");
        assertTrue(router.render().text().contains("사용할 수 있는 키: Enter Esc"));
        tap(KeyNames.ESCAPE);
        assertInstanceOf(MenuScreen.class, router.current());
    }

    @Test
    void enterStartsABattleAgainstTheGuardianOnTheRight() {
        router.showGuardianChallenge();
        tap(KeyNames.ENTER);

        BattleScreen battle = battle();
        GuardianRun run = battle.guardianRun().orElseThrow();
        assertEquals(1, run.attempts());
        assertEquals(java.util.Optional.of(BattlePlayer.TWO), battle.computerSide());
        assertEquals(GameMode.NORMAL, battle.session().snapshot().mode());
        String text = router.render().text();
        assertTrue(text.contains("수호자 도전 1/5 · 견습 수도사"), text);
        assertTrue(text.contains("수도사"), "보드 옆 짧은 이름");
        assertTrue(router.render().rowText(BattleRenderer.ROWS - 1).contains("견습 수도사 · 1초마다 입력"));

        router.update(5_000_000_000L);
        assertTrue(run.playNanos() > 0, "진행한 시간을 기록한다");
    }

    @Test
    void losingOffersAnotherTryAtTheSameGuardian() {
        router.showGuardianChallenge();
        tap(KeyNames.ENTER);
        GuardianRun run = battle().guardianRun().orElseThrow();
        battle().session().handle(BattlePlayer.ONE, GameCommand.QUIT_GAME);
        router.update(FRAME);
        router.update(BattleScreen.RESULT_INPUT_DELAY_NANOS);

        String text = router.render().text();
        assertTrue(text.contains("도전 실패") && text.contains("다시 도전"), text);
        assertEquals(BattleScreen.GUARDIAN_LOSE_ITEMS, battle().resultItems());
        tap(KeyNames.ENTER);

        assertEquals(run, battle().guardianRun().orElseThrow());
        assertEquals(0, run.defeated());
        assertEquals(2, run.attempts());
    }

    @Test
    void beatingAGuardianShowsTheNextOneAndTheMenuItemLeaves() {
        router.showGuardianChallenge();
        tap(KeyNames.ENTER);
        beatGuardian();
        assertTrue(router.render().text().contains("견습 수도사 격파!"));
        assertEquals(BattleScreen.GUARDIAN_WIN_ITEMS, battle().resultItems());
        tap(KeyNames.ENTER);

        GuardianScreen next = intro();
        assertEquals(1, next.run().defeated());
        assertTrue(router.render().text().contains("제 2 관문") && router.render().text().contains("종지기"));

        tap(KeyNames.ENTER);
        beatGuardian();
        tap(KeyNames.DOWN);
        tap(KeyNames.ENTER);
        assertInstanceOf(MenuScreen.class, router.current(), "메뉴로");
    }

    @Test
    void beatingAllFiveClearsTheChallenge() {
        router.showGuardianChallenge();
        for (GuardianStage stage : GuardianStage.ALL) {
            tap(KeyNames.ENTER);
            assertEquals(stage, battle().guardianRun().orElseThrow().stage());
            assertEquals(stage.mode(), battle().session().snapshot().mode());
            beatGuardian();
            if (stage.number() == 5) {
                assertTrue(router.render().text().contains("대성당을 지켜냈습니다!"));
                assertEquals(BattleScreen.GUARDIAN_CLEAR_ITEMS, battle().resultItems());
            }
            tap(KeyNames.ENTER);
        }
        GuardianScreen clear = intro();
        assertTrue(clear.run().cleared());
        String text = router.render().text();
        assertTrue(text.contains("수호자 5명을 모두 이겼습니다") && text.contains("도전 5회"), text);
        assertTrue(text.contains("Enter 메뉴로"));
        router.update(FRAME);
        assertTrue(router.render().sprites().stream().anyMatch(Sprite.Square.class::isInstance), "빛 조각");
        tap(KeyNames.ENTER);
        assertInstanceOf(MenuScreen.class, router.current());
    }

    @Test
    void theLastGuardianRingsTheBellEveryThirtySecondsOfPlay() {
        GuardianRun run = new GuardianRun();
        for (int i = 0; i < 4; i++) {
            run.start();
            run.win();
        }
        router.startGuardianStage(run);
        BattleScreen battle = battle();
        long every = run.stage().skillNanos();

        // 정지한 시간은 세지 않는다.
        tap(battle.keys().pauseKey());
        assertEquals(BattleStatus.PAUSED, battle.session().snapshot().status());
        router.update(every * 2);
        assertEquals(0, battle.session().snapshot().pendingFor(BattlePlayer.ONE).size());
        tap(KeyNames.ENTER); // 재개

        long played = 0;
        while (played < every - FRAME * 2) {
            router.update(FRAME);
            played += FRAME;
        }
        assertEquals(0, battle.session().snapshot().pendingFor(BattlePlayer.ONE).size());
        for (int i = 0; i < 4; i++) {
            router.update(FRAME);
        }
        // 종이 울리면 한 칸이 빈 공격 줄 1줄이 사람의 받을 줄에 들어오거나 이미 보드로 올라왔다.
        var pending = battle.session().snapshot().pendingFor(BattlePlayer.ONE);
        var board = battle.session().snapshot().one().engine().board();
        boolean arrived = pending.size() == 1
                || java.util.Arrays.stream(board[board.length - 1]).anyMatch(c -> c.occupiedBy() == AttackBlock.INSTANCE);
        assertTrue(arrived || battle.session().result().isPresent());
        if (pending.size() == 1) {
            assertEquals(1, pending.get(0).stream().filter(Cell::isEmpty).count());
        }
    }

    @Test
    void theBellAnnouncesItselfOverTheGuardiansBoard() {
        GuardianRun run = new GuardianRun();
        for (int i = 0; i < 4; i++) {
            run.start();
            run.win();
        }
        router.startGuardianStage(run);
        long every = run.stage().skillNanos();
        for (long played = 0; played <= every; played += FRAME) {
            router.update(FRAME);
            if (router.render().sprites().stream()
                    .anyMatch(s -> s instanceof Sprite.Text t && t.text().equals(BattleScreen.BELL))) {
                return;
            }
        }
        assertTrue(battle().session().result().isPresent(), "종이 울렸다면 글자가 떴어야 한다");
    }

    @Test
    void aGuardianBattleWaitsForTheCountdownAndOnlyCountsPlayTime() {
        router.setBattleCountdownNanos(team.tetris.ui.effect.Countdown.DEFAULT_NANOS);
        router.showGuardianChallenge();
        tap(KeyNames.ENTER);
        GuardianRun run = battle().guardianRun().orElseThrow();
        for (int i = 0; i < 60; i++) {
            router.update(FRAME);
        }
        assertTrue(battle().countingDown());
        assertEquals(0, run.playNanos(), "카운트다운은 기록에 넣지 않는다");
    }

    @Test
    void anAddedAttackFollowsTheQueueRulesOnlyWhileRunning() {
        router.startBattle(GameMode.NORMAL);
        LocalBattleSession session = (LocalBattleSession) battle().session();
        List<Cell> line = new java.util.ArrayList<>();
        for (int x = 0; x < 10; x++) {
            line.add(x == 0 ? Cell.EMPTY : Cell.occupiedBy(AttackBlock.INSTANCE));
        }
        assertFalse(session.addAttack(BattlePlayer.ONE, List.of()));
        assertTrue(session.addAttack(BattlePlayer.ONE, List.of(line)));
        assertEquals(1, session.snapshot().pendingFor(BattlePlayer.ONE).size());

        session.handle(BattlePlayer.ONE, GameCommand.PAUSE);
        assertFalse(session.addAttack(BattlePlayer.ONE, List.of(line)), "정지 중에는 넣지 않는다");
        session.handle(BattlePlayer.ONE, GameCommand.RESUME);
        session.handle(BattlePlayer.ONE, GameCommand.QUIT_GAME);
        assertFalse(session.addAttack(BattlePlayer.ONE, List.of(line)), "끝난 뒤에도");
    }

    @Test
    void eachGuardianHasItsOwnSixteenPixelPortraitOnItsIntroduction() {
        GuardianRun run = new GuardianRun();
        java.util.Set<team.tetris.ui.render.PixelArt> seen = new java.util.HashSet<>();
        for (GuardianStage stage : GuardianStage.ALL) {
            router.showGuardianStage(run);
            var portraits = router.render().sprites().stream()
                    .filter(Sprite.Pixels.class::isInstance).map(s -> ((Sprite.Pixels) s).art()).toList();
            assertEquals(1, portraits.size(), stage.name());
            assertEquals(GuardianPortraits.of(stage.number()), portraits.get(0));
            assertEquals(16, portraits.get(0).width());
            assertEquals(16, portraits.get(0).height());
            seen.add(portraits.get(0));
            assertTrue(router.render().text().contains("· " + stage.traits().get(0)));
            run.start();
            run.win();
        }
        assertEquals(5, seen.size(), "다섯 모두 다른 그림");
        router.showGuardianStage(run);
        assertEquals(5, router.render().sprites().stream().filter(Sprite.Pixels.class::isInstance).count(),
                "클리어 화면에는 이긴 수호자 다섯이 늘어선다");
        assertEquals(GuardianPortraits.MONK, GuardianPortraits.of(6), "다섯보다 많으면 앞에서부터");
    }

    @Test
    void leavingForTheMenuKeepsTheProgressUntilTheProgramCloses() {
        router.showGuardianChallenge();
        tap(KeyNames.ENTER);
        beatGuardian();
        tap(KeyNames.DOWN);
        tap(KeyNames.ENTER); // 결과 메뉴의 "메뉴로"
        assertInstanceOf(MenuScreen.class, router.current());

        router.showGuardianChallenge();
        GuardianRun run = intro().run();
        assertEquals(1, run.defeated(), "이긴 수호자는 그대로");
        assertTrue(router.render().text().contains("제 2 관문"));
        assertTrue(router.render().text().contains("Enter 도전 · R 처음부터 · Esc 메뉴로"));

        // 대전 도중 그만두고 나가도 같은 관문에서 이어 한다.
        tap(KeyNames.ENTER);
        tap(battle().keys().pauseKey());
        tap(KeyNames.DOWN);
        tap(KeyNames.DOWN);
        tap(KeyNames.ENTER); // 그만두고 메뉴로
        assertInstanceOf(MenuScreen.class, router.current());
        router.showGuardianChallenge();
        assertEquals(run, intro().run());
        assertEquals(1, intro().run().defeated());
        assertEquals(2, intro().run().attempts());
    }

    @Test
    void rStartsAgainFromTheFirstGuardianOnlyOnceSomethingWasTried() {
        router.showGuardianChallenge();
        GuardianRun fresh = intro().run();
        tap("R");
        assertEquals(fresh, intro().run(), "아직 도전하지 않았으면 R은 안내만 보여 준다");
        assertTrue(router.render().text().contains("사용할 수 있는 키: Enter Esc"));

        tap(KeyNames.ENTER);
        beatGuardian();
        tap(KeyNames.ENTER); // 다음 수호자 소개
        assertEquals(1, intro().run().defeated());
        tap("X");
        assertTrue(router.render().text().contains("사용할 수 있는 키: Enter R Esc"));
        tap("R");

        GuardianRun restarted = intro().run();
        assertTrue(restarted != fresh);
        assertEquals(0, restarted.defeated());
        assertEquals(0, restarted.attempts());
        assertTrue(router.render().text().contains("제 1 관문"));
        router.showMenu();
        router.showGuardianChallenge();
        assertEquals(restarted, intro().run());
    }

    @Test
    void afterAClearTheNextChallengeStartsFromTheBeginning() {
        router.showGuardianChallenge();
        GuardianRun first = intro().run();
        for (int i = 0; i < GuardianStage.ALL.size(); i++) {
            tap(KeyNames.ENTER);
            beatGuardian();
            tap(KeyNames.ENTER);
        }
        assertTrue(intro().run().cleared());
        assertFalse(router.render().text().contains("R 처음부터"));
        tap(KeyNames.ENTER); // 메뉴로

        router.showGuardianChallenge();
        assertTrue(intro().run() != first);
        assertEquals(0, intro().run().defeated());
    }

    @Test
    void eachProgramRunStartsWithoutProgress() {
        router.showGuardianChallenge();
        tap(KeyNames.ENTER);
        beatGuardian();
        ScreenRouter another = new TestApplication().router();
        another.showGuardianChallenge();
        assertEquals(0, ((GuardianScreen) another.current()).run().defeated());
    }

    @Test
    void playTimeIsShownAsMinutesAndSeconds() {
        assertEquals("0:00", GuardianScreen.clock(0));
        assertEquals("1:35", GuardianScreen.clock(95_000_000_000L));
    }
}
