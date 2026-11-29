package team.tetris.ui.screen;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import team.tetris.application.GameCommand;
import team.tetris.application.battle.BattleEnd;
import team.tetris.application.battle.BattlePlayer;
import team.tetris.application.battle.BattleResult;
import team.tetris.application.battle.BattleSession;
import team.tetris.application.battle.BattleSnapshot;
import team.tetris.application.battle.BattleStatus;
import team.tetris.application.battle.ComputerPlayer;
import team.tetris.application.battle.GuardianRun;
import team.tetris.application.battle.GuardianStage;
import team.tetris.application.battle.LocalBattleSession;
import team.tetris.application.battle.StartedBattle;
import team.tetris.application.model.Settings;
import team.tetris.ui.ScreenRouter;
import team.tetris.ui.effect.BoardFrame;
import team.tetris.ui.effect.BoardFrames;
import team.tetris.ui.effect.BoardGeometry;
import team.tetris.ui.effect.Countdown;
import team.tetris.ui.effect.Effects;
import team.tetris.ui.input.BattleKeys;
import team.tetris.ui.input.InputMapper;
import team.tetris.ui.input.KeyNames;
import team.tetris.ui.input.RepeatController;
import team.tetris.ui.render.BattleOverlay;
import team.tetris.ui.render.BattleRenderer;
import team.tetris.ui.render.TextFrame;
import team.tetris.ui.render.palette.ColorPalette;

/**
 * 로컬 대전 화면 (3차 카드 19). 두 플레이어의 키를 각자의 조작으로 바꿔 큐에 넣고, 매 프레임 대전 시간을
 * 먼저 흘린 뒤 큐 순서대로 전달한다 ({@link GameScreen}과 같은 시간·스레드 계약).
 *
 * <ul>
 *   <li>키 반복은 키마다 따로 만들므로 두 명이 동시에 누르고 있어도 서로의 반복이 끊기지 않는다 (H3-06).</li>
 *   <li>한 플레이어가 줄 삭제 연출 중이면 그 플레이어의 조작만 보관했다가 연출이 끝나면 전달한다.
 *       상대 플레이어는 그대로 조작한다.</li>
 *   <li>일시정지 키나 게임 메뉴 키를 누르면 두 보드가 함께 멈추고 메뉴가 열린다 (안건 ⑱). 일시정지 키는
 *       두 사람이 같이 쓰므로 메뉴에서 기권할 플레이어를 고르게 하고, 승패 없이 그만두는 항목도 둔다.</li>
 *   <li>결과가 나오면 승자를 보여 준 뒤 다시 대전 / 메뉴로 / 프로그램 종료를 고른다. 기록은 남기지 않는다
 *       (R3-12, R3-13, H3-14).</li>
 *   <li>시작하면 3·2·1·GO 카운트다운 동안 두 보드를 멈춰 두 사람이 동시에 출발한다. 카운트다운 중 누른 키는
 *       받지 않는다. 화면 효과({@link Effects})는 두 보드를 지켜보며 줄 삭제·공격·결과를 그린다.</li>
 *   <li>컴퓨터 대전(도전 과제 CH-1)이면 사람이 고른 쪽(1P 또는 2P)의 반대쪽을 {@link ComputerPlayer}가
 *       정해진 간격마다 키 하나씩 넣어 조작한다. 사람은 고른 쪽의 대전 키를 쓰고, 컴퓨터 쪽 키는 무시한다.
 *       기권 항목은 사람 하나만 둔다.</li>
 *   <li>「대성당 수호자 도전」이면 사람은 1P, 오른쪽은 그 단계의 수호자다. 맨 위에 단계를 보여 주고, 결과 메뉴는
 *       이기면 다음 수호자로, 지면 같은 수호자에게 다시 도전한다. 마지막 수호자는 정해진 간격마다 심판의 종을
 *       울려 사람에게 공격 줄 1줄을 보낸다. 실제로 진행한 시간만 도전 기록에 더한다.</li>
 * </ul>
 */
public final class BattleScreen implements Screen {

    /** 결과가 나온 직후 조작 키가 그대로 결과 메뉴를 고르지 않도록 잠시 입력을 받지 않는다. */
    static final long RESULT_INPUT_DELAY_NANOS = 800_000_000L;
    static final List<String> PAUSE_ITEMS = List.of("재개", "1P 기권", "2P 기권", "그만두고 메뉴로", "프로그램 종료");
    static final List<String> COMPUTER_PAUSE_ITEMS = List.of("재개", "기권", "그만두고 메뉴로", "프로그램 종료");
    static final List<String> RESULT_ITEMS = List.of("다시 대전", "메뉴로", "프로그램 종료");
    static final List<String> GUARDIAN_WIN_ITEMS = List.of("다음 수호자", "메뉴로");
    static final List<String> GUARDIAN_CLEAR_ITEMS = List.of("클리어 화면", "메뉴로");
    static final List<String> GUARDIAN_LOSE_ITEMS = List.of("다시 도전", "메뉴로");
    static final String BELL = "심판의 종!";
    private static final java.awt.Color BELL_COLOR = new java.awt.Color(255, 200, 90);
    private static final int RESUME_ITEM = 0;
    private static final int FORFEIT_ONE_ITEM = 1;
    private static final int FORFEIT_TWO_ITEM = 2;
    private static final int ABORT_ITEM = 3;
    private static final int REMATCH_ITEM = 0;
    private static final int MENU_ITEM = 1;

    /** 큐에 쌓인 한 번의 조작. 공통 명령(정지·재개)은 player가 누구든 양쪽에 적용된다. */
    private record Input(BattlePlayer player, GameCommand command) {
    }

    private final ScreenRouter router;
    private final BattleSession session;
    private final BattleKeys keys;
    private final RepeatController repeats;
    private final BattleRenderer renderer;
    private final ColorPalette palette;
    private final String settingsWarning;
    private final Deque<Input> pending = new ArrayDeque<>();
    private final Map<BattlePlayer, Deque<GameCommand>> animationInput = new EnumMap<>(BattlePlayer.class);
    private long clockNanos;
    private long resultNanos;
    private int cursor;
    private boolean resultSeen;
    private boolean left;
    /** 컴퓨터. 두 사람이 하는 대전이면 null. */
    private final ComputerPlayer computer;
    /** 컴퓨터가 조작하는 쪽. 두 사람이 하는 대전이면 null. */
    private final BattlePlayer computerSide;
    private final long computerIntervalNanos;
    /** 컴퓨터가 마지막으로 키를 누른 뒤 흐른 진행 시간. 정지 중에는 흐르지 않는다. */
    private long computerClockNanos;
    /** 수호자 도전의 진행 상황. 수호자 도전이 아니면 null. */
    private final GuardianRun run;
    /** 이 대전의 수호자. 이기면 진행 상황은 다음 단계로 넘어가므로 화면은 처음 수호자를 따로 기억한다. */
    private final GuardianStage guardian;
    /** 수호자가 마지막으로 특수 능력을 쓴 뒤 흐른 진행 시간. */
    private long skillClockNanos;
    private final java.util.Random bellHoles = new java.util.Random(GameScreen.EFFECT_SEED);

    public BattleScreen(ScreenRouter router, StartedBattle started) {
        this(router, started, (BattlePlayer) null);
    }

    /** @param computerSide 컴퓨터가 조작할 쪽 (도전 과제 CH-1). null이면 두 사람이 한다 */
    public BattleScreen(ScreenRouter router, StartedBattle started, BattlePlayer computerSide) {
        this(router, started, new RepeatController(), computerSide);
    }

    BattleScreen(ScreenRouter router, StartedBattle started, RepeatController repeats) {
        this(router, started, repeats, null);
    }

    BattleScreen(ScreenRouter router, StartedBattle started, RepeatController repeats, BattlePlayer computerSide) {
        this(router, started, repeats, computerSide, null);
    }

    /** 「대성당 수호자 도전」의 지금 단계. 사람은 1P, 수호자는 2P(오른쪽)다. */
    public BattleScreen(ScreenRouter router, StartedBattle started, GuardianRun run) {
        this(router, started, new RepeatController(), BattlePlayer.TWO, Objects.requireNonNull(run, "run"));
    }

    private BattleScreen(ScreenRouter router, StartedBattle started, RepeatController repeats,
                         BattlePlayer computerSide, GuardianRun run) {
        this.router = Objects.requireNonNull(router, "router");
        this.session = started.session();
        Settings settings = started.settings().value();
        this.keys = BattleKeys.from(settings);
        this.repeats = repeats;
        this.palette = ColorPalette.of(settings.colorBlindMode());
        this.run = run;
        this.computerSide = computerSide;
        GuardianStage stage = run == null ? null : run.stage();
        this.guardian = stage;
        this.computer = stage != null ? stage.computer()
                : computerSide != null ? ComputerPlayer.forDifficulty(session.snapshot().difficulty()) : null;
        this.computerIntervalNanos = stage != null ? stage.intervalNanos()
                : ComputerPlayer.intervalNanos(session.snapshot().difficulty());
        String note = stage != null ? stage.name() + " · " + seconds(computerIntervalNanos) + "초마다 입력"
                : "컴퓨터가 " + seconds(computerIntervalNanos) + "초마다 "
                        + (computer != null && computer.looksAhead() ? "누르고 NEXT까지 봄" : "키를 누릅니다");
        this.renderer = new BattleRenderer(palette, keys, computerSide, computerSide != null ? note : null);
        if (stage != null) {
            renderer.setTitle("수호자 도전 " + stage.number() + "/" + run.stages().size() + " · " + stage.name());
            renderer.setComputerName(stage.shortName());
        }
        this.settingsWarning = started.settings().error().isPresent()
                ? "설정을 읽지 못해 기본값으로 진행합니다" : null;
        for (BattlePlayer player : BattlePlayer.values()) {
            animationInput.put(player, new ArrayDeque<>());
        }
        this.countdown = new Countdown(router.battleCountdownNanos());
    }

    /** 시작 카운트다운. 끝나기 전에는 대전 시간이 흐르지 않는다. */
    private final Countdown countdown;
    /** 화면 효과. 게임 진행과는 무관하다. */
    private final Effects effects = new Effects(GameScreen.EFFECT_SEED);

    /** 시작 카운트다운이 진행 중인가. */
    public boolean countingDown() {
        return countdown.running();
    }

    /** 화면 효과 (테스트용). */
    Effects effects() {
        return effects;
    }

    private BoardGeometry geometryOf(BattlePlayer player) {
        var engine = session.snapshot().of(player).engine();
        return BattleRenderer.geometryOf(player, engine.board()[0].length, engine.board().length);
    }

    /** 두 보드의 상태를 효과에 알리고 시간을 흘린다. 정지 중에는 효과도 멈춘다. */
    private void tickEffects(long elapsedNanos) {
        BattleSnapshot now = session.snapshot();
        if (now.status() == BattleStatus.PAUSED) {
            return;
        }
        Optional<BattleResult> result = session.result();
        for (BattlePlayer player : BattlePlayer.values()) {
            BoardFrame.Outcome outcome = result.map(r -> r.end() == BattleEnd.ABORTED
                    ? BoardFrame.Outcome.PLAYING : r.draw() ? BoardFrame.Outcome.DRAW
                    : r.winner() == player ? BoardFrame.Outcome.WON : BoardFrame.Outcome.LOST)
                    .orElse(BoardFrame.Outcome.PLAYING);
            effects.watch(player.ordinal(), geometryOf(player), BoardFrames.of(now.of(player),
                    now.pendingFor(player).size(), outcome, EffectEvents.colors(palette)), geometryOf(player.opponent()));
        }
        effects.update(elapsedNanos);
    }

    /** 이 화면이 진행 중인 대전 (테스트용). */
    public BattleSession session() {
        return session;
    }

    /** 일시정지 메뉴나 결과 메뉴에서 고른 항목. */
    public int cursor() {
        return cursor;
    }

    public BattleKeys keys() {
        return keys;
    }

    /** 컴퓨터와 하는 대전인지. */
    public boolean againstComputer() {
        return computer != null;
    }

    /** 컴퓨터가 조작하는 쪽. 두 사람이 하면 empty. */
    public Optional<BattlePlayer> computerSide() {
        return Optional.ofNullable(computerSide);
    }

    /** 수호자 도전의 진행 상황. 수호자 도전이 아니면 empty. */
    public Optional<GuardianRun> guardianRun() {
        return Optional.ofNullable(run);
    }

    /** 사람이 이겼는가 (수호자 도전 결과용). 무승부는 이긴 것이 아니다. */
    private boolean humanWon() {
        return session.result().map(r -> r.winner() == BattlePlayer.ONE).orElse(false);
    }

    /** 결과 메뉴 항목. 수호자 도전은 이기면 다음 수호자(마지막이면 클리어), 지면 다시 도전. */
    List<String> resultItems() {
        if (run == null) {
            return RESULT_ITEMS;
        }
        return humanWon() ? (run.cleared() ? GUARDIAN_CLEAR_ITEMS : GUARDIAN_WIN_ITEMS) : GUARDIAN_LOSE_ITEMS;
    }

    /** 일시정지 메뉴 항목. 컴퓨터 대전에서는 기권할 사람이 하나뿐이다. */
    List<String> pauseItems() {
        return computer != null ? COMPUTER_PAUSE_ITEMS : PAUSE_ITEMS;
    }

    /** 0.75 → "0.75", 1.0 → "1". */
    private static String seconds(long nanos) {
        return java.math.BigDecimal.valueOf(nanos, 9).stripTrailingZeros().toPlainString();
    }

    // ---- 입력 ----

    @Override
    public void onKeyPressed(String key) {
        if (left) {
            return;
        }
        if (session.result().isPresent()) {
            pressInResult(key);
            return;
        }
        switch (session.snapshot().status()) {
            case RUNNING -> pressDuringPlay(key);
            case PAUSED -> pressInPauseMenu(key);
            case FINISHED -> {
            }
        }
    }

    private void pressDuringPlay(String key) {
        if (countdown.running()) {
            return; // 카운트다운 중에는 두 사람 모두 기다린다.
        }
        if (key.equals(keys.pauseKey()) || key.equals(keys.menuKey())) {
            if (repeats.press(key, clockNanos, false)) {
                pending.add(new Input(BattlePlayer.ONE, GameCommand.PAUSE));
            }
            return;
        }
        Optional<BattleKeys.Binding> binding = keys.bindingFor(key);
        if (binding.isEmpty() || binding.get().player() == computerSide) {
            return;
        }
        GameCommand command = binding.get().command();
        if (!repeats.press(key, clockNanos, InputMapper.isRepeatable(command))) {
            return; // 떼지 않은 키의 OS 자동 반복 (반복은 직접 만든다)
        }
        pending.add(new Input(binding.get().player(), command));
    }

    private void pressInPauseMenu(String key) {
        if (!repeats.press(key, clockNanos, false)) {
            return;
        }
        if (isSelectKey(key)) {
            choosePauseItem();
        } else if (key.equals(keys.resumeKey()) || key.equals(keys.menuKey())) {
            pending.add(new Input(BattlePlayer.ONE, GameCommand.RESUME));
        } else {
            moveCursor(key, pauseItems().size());
        }
    }

    private void choosePauseItem() {
        if (computer != null) {
            switch (cursor) {
                case 0 -> pending.add(new Input(BattlePlayer.ONE, GameCommand.RESUME));
                case 1 -> pending.add(new Input(computerSide.opponent(), GameCommand.QUIT_GAME));
                case 2 -> leave(router::showMenu);
                default -> leave(router::exit);
            }
            return;
        }
        switch (cursor) {
            case RESUME_ITEM -> pending.add(new Input(BattlePlayer.ONE, GameCommand.RESUME));
            case FORFEIT_ONE_ITEM -> pending.add(new Input(BattlePlayer.ONE, GameCommand.QUIT_GAME));
            case FORFEIT_TWO_ITEM -> pending.add(new Input(BattlePlayer.TWO, GameCommand.QUIT_GAME));
            case ABORT_ITEM -> leave(router::showMenu);
            default -> leave(router::exit);
        }
    }

    private void pressInResult(String key) {
        // 대기 중에도 누른 키를 기록해, 대기가 끝난 뒤 OS 자동 반복을 새 입력으로 받지 않는다.
        if (!repeats.press(key, clockNanos, false) || resultNanos < RESULT_INPUT_DELAY_NANOS) {
            return;
        }
        if (isSelectKey(key)) {
            if (run != null) {
                chooseGuardianResult();
                return;
            }
            switch (cursor) {
                case REMATCH_ITEM -> leave(this::rematch);
                case MENU_ITEM -> leave(router::showMenu);
                default -> leave(router::exit);
            }
        } else {
            moveCursor(key, resultItems().size());
        }
    }

    private void chooseGuardianResult() {
        if (cursor != 0) {
            leave(router::showMenu);
        } else if (humanWon()) {
            leave(() -> router.showGuardianStage(run));
        } else {
            leave(() -> router.startGuardianStage(run));
        }
    }

    /** 같은 모드·같은 시간제한으로 새 대전. */
    private void rematch() {
        BattleSnapshot last = session.snapshot();
        java.time.Duration limit = last.timer() == null ? null : java.time.Duration.ofNanos(last.timer().limitNanos());
        if (computer != null) {
            router.startComputerBattle(last.mode(), computerSide.opponent());
        } else {
            router.startBattle(last.mode(), limit);
        }
    }

    /** 메뉴 선택: Enter 또는 Space. 두 사람 누구나 고를 수 있다. */
    private static boolean isSelectKey(String key) {
        return KeyNames.ENTER.equals(key) || "SPACE".equals(key);
    }

    /** 메뉴 이동: ↑·↓(2P 쪽) 또는 W·S(1P 쪽). */
    private void moveCursor(String key, int size) {
        if (KeyNames.UP.equals(key) || "W".equals(key)) {
            cursor = Math.floorMod(cursor - 1, size);
        } else if (KeyNames.DOWN.equals(key) || "S".equals(key)) {
            cursor = Math.floorMod(cursor + 1, size);
        }
    }

    private void leave(Runnable next) {
        if (session.result().isEmpty()) {
            session.abort();
        }
        left = true;
        clearPendingInput();
        next.run();
    }

    @Override
    public void onKeyReleased(String key) {
        repeats.release(key);
    }

    @Override
    public void onFocusLost() {
        clearPendingInput();
        if (!left && session.snapshot().status() == BattleStatus.RUNNING) {
            pending.add(new Input(BattlePlayer.ONE, GameCommand.PAUSE));
        }
    }

    private void clearPendingInput() {
        pending.clear();
        animationInput.values().forEach(Deque::clear);
        repeats.releaseAll();
    }

    // ---- 시간 ----

    @Override
    public void update(long elapsedNanos) {
        if (left) {
            return;
        }
        clockNanos += elapsedNanos;
        if (session.result().isPresent()) {
            showResult(elapsedNanos);
            tickEffects(elapsedNanos);
            return;
        }
        if (countdown.running() && session.snapshot().status() == BattleStatus.RUNNING) {
            countdown.advance(elapsedNanos);
            tickEffects(elapsedNanos);
            return;
        }
        countdown.advance(elapsedNanos); // 카운트다운 뒤의 GO! 글자를 흐리게 지운다.
        BattleSnapshot before = session.snapshot();
        if (before.status() == BattleStatus.RUNNING && before.timer() != null
                && elapsedNanos >= before.timer().remainingNanos()) {
            // 이번 프레임 안에 시간제한이 끝난다. 큐의 입력은 만료 전에 눌린 것이므로 시간을 흘리기 전에
            // 전달한다. 그렇지 않으면 마지막 프레임의 입력이 결과 뒤로 밀려 버려진다 (안건 ㉓).
            deliverPending();
        }
        session.update(elapsedNanos);
        BattleSnapshot now = session.snapshot();
        if (now.status() == BattleStatus.RUNNING) {
            for (String key : repeats.due(clockNanos)) {
                keys.bindingFor(key).filter(binding -> InputMapper.isRepeatable(binding.command()))
                        .filter(binding -> binding.player() != computerSide)
                        .ifPresent(binding -> pending.add(new Input(binding.player(), binding.command())));
            }
            pressComputerKey(now, elapsedNanos);
            if (run != null) {
                run.addPlayTime(elapsedNanos);
                ringBell(elapsedNanos);
            }
            for (BattlePlayer player : BattlePlayer.values()) {
                if (now.of(player).lineClearAnimation() == null) {
                    // 연출 중에 보관한 조작을 이번 프레임의 새 입력보다 먼저 전달한다.
                    Deque<GameCommand> held = animationInput.get(player);
                    while (!held.isEmpty()) pending.addFirst(new Input(player, held.removeLast()));
                }
            }
        }
        deliverPending();
        if (session.result().isPresent()) {
            showResult(0);
        }
        tickEffects(elapsedNanos);
    }

    /**
     * 진행 중에 시간이 간격만큼 흐르면 컴퓨터가 키 하나를 누른다. 줄 삭제 연출 중에는 기다렸다가 연출이 끝나면
     * 바로 누른다. 한 프레임이 길어도 한 번만 눌러 사람처럼 한 번에 한 키씩 넣는다.
     */
    private void pressComputerKey(BattleSnapshot now, long elapsedNanos) {
        if (computer == null) {
            return;
        }
        computerClockNanos = Math.min(computerIntervalNanos, computerClockNanos + elapsedNanos);
        if (computerClockNanos < computerIntervalNanos || now.of(computerSide).lineClearAnimation() != null) {
            return;
        }
        computerClockNanos = 0;
        computer.nextCommand(now.of(computerSide).engine())
                .ifPresent(command -> pending.add(new Input(computerSide, command)));
    }

    /**
     * 마지막 수호자의 심판의 종: 정해진 시간마다 사람에게 빈칸 하나가 있는 공격 줄 1줄을 보낸다. 보통 공격과 같은
     * 받을 줄 대기열에 들어가므로 10줄 제한을 따르고, 공격 구슬도 수호자 보드에서 날아간다.
     */
    private void ringBell(long elapsedNanos) {
        long every = guardian.skillNanos();
        if (every == 0 || !(session instanceof LocalBattleSession local)) {
            return;
        }
        skillClockNanos += elapsedNanos;
        if (skillClockNanos < every) {
            return;
        }
        skillClockNanos -= every;
        int width = session.snapshot().of(BattlePlayer.ONE).engine().board()[0].length;
        int hole = bellHoles.nextInt(width);
        List<team.tetris.core.Cell> line = new java.util.ArrayList<>();
        for (int x = 0; x < width; x++) {
            line.add(x == hole ? team.tetris.core.Cell.EMPTY
                    : team.tetris.core.Cell.occupiedBy(team.tetris.core.AttackBlock.INSTANCE));
        }
        if (local.addAttack(BattlePlayer.ONE, List.of(line))) {
            effects.announce(geometryOf(BattlePlayer.TWO), BELL, BELL_COLOR);
        }
    }

    /** 큐에 쌓인 입력을 순서대로 전달한다. 결과가 나오면 남은 입력은 버린다. */
    private void deliverPending() {
        while (!pending.isEmpty() && session.result().isEmpty()) {
            BattleStatus before = session.snapshot().status();
            Input input = pending.poll();
            if (before == BattleStatus.RUNNING && isPlay(input.command())
                    && session.snapshot().of(input.player()).lineClearAnimation() != null) {
                animationInput.get(input.player()).add(input.command());
                continue;
            }
            var beforeCommand = input.command() == GameCommand.HARD_DROP && before == BattleStatus.RUNNING
                    ? session.snapshot().of(input.player()) : null;
            session.handle(input.player(), input.command());
            if (beforeCommand != null) {
                EffectEvents.hardDrop(effects, geometryOf(input.player()), beforeCommand, palette);
            }
            BattleStatus after = session.snapshot().status();
            if (before != after && (before == BattleStatus.PAUSED || after == BattleStatus.PAUSED)) {
                // 일시정지 메뉴와 게임 사이에 이전 입력이 넘어가지 않도록 새로 눌러야 한다.
                clearPendingInput();
                router.ignoreHeldKeys();
                cursor = RESUME_ITEM;
            }
        }
    }

    private static boolean isPlay(GameCommand command) {
        return command != GameCommand.PAUSE && command != GameCommand.RESUME && command != GameCommand.QUIT_GAME;
    }

    /** 결과가 처음 나온 프레임에 입력을 비우고 결과 메뉴를 준비한다. */
    private void showResult(long elapsedNanos) {
        if (!resultSeen) {
            resultSeen = true;
            if (run != null && humanWon()) {
                // 이긴 순간 기록한다. 결과 메뉴에서 "메뉴로"를 골라도 다음에 이어서 다음 수호자부터 한다.
                run.win();
            }
            clearPendingInput();
            router.ignoreHeldKeys();
            cursor = REMATCH_ITEM;
            resultNanos = 0;
            return;
        }
        resultNanos = Math.min(RESULT_INPUT_DELAY_NANOS, resultNanos + elapsedNanos);
    }

    // ---- 그리기 ----

    @Override
    public TextFrame render() {
        BattleSnapshot snapshot = session.snapshot();
        TextFrame frame = renderer.render(snapshot);
        if (settingsWarning != null) {
            frame.put(1, BattleRenderer.ROWS - 2, settingsWarning, palette.warningStyle());
        }
        Optional<BattleResult> result = session.result();
        if (result.isPresent()) {
            frame.shade();
            drawOutcomeTags(frame, result.get());
            String title = run == null
                    ? resultTitle(result.get(), renderer.nameOf(BattlePlayer.ONE), renderer.nameOf(BattlePlayer.TWO))
                    : !humanWon() ? "도전 실패" : run.cleared() ? "대성당을 지켜냈습니다!" : guardian.name() + " 격파!";
            drawMenu(frame, title,
                    scoreLine(result.get(), renderer.nameOf(BattlePlayer.ONE), renderer.nameOf(BattlePlayer.TWO)),
                    resultItems());
        } else if (snapshot.status() == BattleStatus.PAUSED) {
            frame.shade();
            drawMenu(frame, "일시정지", null, pauseItems());
        }
        if (snapshot.status() != BattleStatus.PAUSED) {
            effects.draw(frame);
            countdown.draw(frame, BattleRenderer.COLUMNS / 2f, BattleRenderer.ROWS / 2f - 1);
        }
        return frame;
    }

    static String resultTitle(BattleResult result) {
        return resultTitle(result, "1P", "2P");
    }

    static String resultTitle(BattleResult result, String oneName, String twoName) {
        if (result.end() == BattleEnd.ABORTED) {
            return "대전 중단";
        }
        if (result.end() == BattleEnd.TIME_UP_DRAW) {
            return "시간 종료 · 무승부";
        }
        if (result.draw()) {
            return "무승부";
        }
        String winner = result.winner() == BattlePlayer.ONE ? oneName : twoName;
        return switch (result.end()) {
            case FORFEIT -> winner + " 승리 (기권승)";
            case TIME_UP -> "시간 종료 · " + winner + " 승리!";
            default -> winner + " 승리!";
        };
    }

    private static String scoreLine(BattleResult result, String oneName, String twoName) {
        return oneName + " " + result.scoreOne() + "  :  " + result.scoreTwo() + " " + twoName;
    }

    /** 각 보드 위쪽에 승리·패배를 표시한다. */
    private void drawOutcomeTags(TextFrame frame, BattleResult result) {
        for (BattlePlayer player : BattlePlayer.values()) {
            if (result.winner() == player) {
                BattleOverlay.outcomeTag(frame, palette, BattleRenderer.leftOf(player), "WIN", true);
            } else if (result.winner() == player.opponent() || result.draw()) {
                BattleOverlay.outcomeTag(frame, palette, BattleRenderer.leftOf(player), result.draw() ? "DRAW" : "LOSE",
                        false);
            }
        }
    }

    /** 화면 가운데 메뉴 상자. 메뉴 조작 키 안내를 맨 아래에 둔다. */
    private void drawMenu(TextFrame frame, String title, String subtitle, List<String> items) {
        BattleOverlay.dialog(frame, palette, title, subtitle, items, cursor, "↑↓ / W S 이동 · Enter 선택");
    }
}
