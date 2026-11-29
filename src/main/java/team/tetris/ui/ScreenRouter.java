package team.tetris.ui;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import team.tetris.application.ApplicationContext;
import team.tetris.application.battle.BattlePlayer;
import team.tetris.application.EndGameView;
import team.tetris.application.GameResult;
import team.tetris.application.debug.DebugSetup;
import team.tetris.application.debug.DebugSession;
import team.tetris.application.model.LoadResult;
import team.tetris.application.model.ScoreEntry;
import team.tetris.application.model.GameMode;
import team.tetris.application.model.Difficulty;
import team.tetris.application.model.Settings;
import team.tetris.application.port.StorageException;
import team.tetris.ui.render.TextFrame;
import team.tetris.ui.render.palette.ColorPalette;
import team.tetris.ui.screen.BattleScreen;
import team.tetris.ui.screen.GameScreen;
import team.tetris.ui.screen.BattleScreen;
import team.tetris.ui.screen.MenuScreen;
import team.tetris.ui.screen.MenuScreen.MenuItem;
import team.tetris.ui.screen.NameEntryScreen;
import team.tetris.ui.screen.ScoreboardScreen;
import team.tetris.ui.screen.Screen;
import team.tetris.ui.screen.P2pLobbyScreen;
import team.tetris.ui.screen.SettingsScreen;

/**
 * 화면 전환과 application 서비스 호출을 한곳에 모은다. 화면들은 다음 화면을 직접 만들지 않고 이
 * 라우터에 요청한다. Swing을 모르므로 가짜 ApplicationContext로 화면 흐름 전체를 테스트할 수 있다.
 *
 * <p>게임 종료 뒤의 흐름은 {@code EndGameCoordinator}가 돌려주는 단계를 그대로 따른다:
 * RETURN_MENU → 메뉴, NAME_REQUIRED/CHECKING → 이름 입력, SHOW_SCOREBOARD → 순위표.
 *
 * <p>화면이 바뀔 때 누르고 있던 키는 한 번 뗄 때까지 새 화면에 전달하지 않는다. 그렇지 않으면
 * Enter를 조금 길게 누른 것만으로 OS 자동 반복이 이름 입력 → 순위표 → 메뉴 → 새 게임까지 이어진다.
 */
public final class ScreenRouter {

    private final ApplicationContext application;
    private final Runnable exitAction;
    private final Consumer<Settings> settingsListener;
    /** 지금 눌려 있는 키. */
    private final Set<String> heldKeys = new HashSet<>();
    /** 뗄 때까지 무시할 키 (화면 전환 전부터 누르고 있던 키). */
    private final Set<String> ignoredUntilRelease = new HashSet<>();
    /** 키 코드가 없는 문자 이벤트를 직전 키 눌림과 연결한다. */
    private String lastPressedKey;
    private final Deque<DebugSetup> debugSetupHistory = new ArrayDeque<>();
    private Settings settings;
    private String notice;
    private Screen current;
    private boolean exited;

    /**
     * @param exitAction       프로그램을 끌 때 한 번 실행 (창 닫기)
     * @param settingsListener 설정이 바뀌어 저장된 뒤 호출 (창 크기 다시 맞추기)
     */
    public ScreenRouter(ApplicationContext application, LoadResult<Settings> initialSettings,
                        Runnable exitAction, Consumer<Settings> settingsListener) {
        this.application = Objects.requireNonNull(application, "application");
        this.exitAction = Objects.requireNonNull(exitAction, "exitAction");
        this.settingsListener = Objects.requireNonNull(settingsListener, "settingsListener");
        this.settings = initialSettings.value();
        this.notice = initialSettings.error().isPresent() ? "설정을 읽지 못해 기본값을 사용합니다" : null;
        showMenu();
    }

    public Screen current() {
        return current;
    }

    public Settings settings() {
        return settings;
    }

    public ColorPalette palette() {
        return ColorPalette.of(settings.colorBlindMode());
    }

    /** 메뉴 화면에 보여줄 안내 (예: 설정 파일을 읽지 못함). */
    public Optional<String> notice() {
        return Optional.ofNullable(notice);
    }

    public boolean hasExited() {
        return exited;
    }

    // ---- 화면 전환 ----

    public void showMenu() {
        debugSession().filter(debug -> debug.result().isEmpty())
                .ifPresent(debug -> debug.handle(team.tetris.application.GameCommand.QUIT_GAME));
        show(new MenuScreen(this, menuItems(), MENU_GROUP_STARTS));
        debugSetupHistory.clear();
    }

    /**
     * 시작 메뉴에서 새 묶음이 시작하는 항목 번호: 1인 게임(일반·아이템) / 대전(로컬·P2P) / 설정·기록·종료.
     * 묶음 사이에 빈 줄을 두어 항목이 붙어 보이지 않게 한다. 메뉴를 추가하면 함께 맞춘다.
     */
    public static final java.util.Set<Integer> MENU_GROUP_STARTS = java.util.Set.of(2, 4);

    /** 시작 메뉴 항목. 메뉴를 추가하려면 여기에 한 줄을 더한다. */
    public List<MenuItem> menuItems() {
        return List.of(
                new MenuItem("일반 모드", this::startGame),
                new MenuItem("아이템 모드", this::startItemGame),
                new MenuItem("대전 모드", this::showBattleModes),
                new MenuItem("P2P 대전", this::showP2pLobby),
                new MenuItem("설정", this::showSettings),
                new MenuItem("스코어보드", this::showScoreboard),
                new MenuItem("종료", this::exit));
    }

    public void showP2pLobby() {
        show(new P2pLobbyScreen(this, application.newP2pLobby()));
    }

    public void startP2pMatch(team.tetris.application.network.P2pLobby lobby,
                               team.tetris.application.network.P2pLobby.StartedMatch started) {
        show(new team.tetris.ui.screen.P2pMatchScreen(this, lobby, application.newP2pMatch(started)));
    }

    public void returnToP2pLobby(team.tetris.application.network.P2pLobby lobby) {
        lobby.returnAfterResult();
        show(new P2pLobbyScreen(this, lobby));
    }

    /** 일반 모드 시작. */
    public void startGame() {
        show(new GameScreen(this, application.newGame(GameMode.NORMAL)));
        debugSetupHistory.clear();
    }

    /** 아이템 모드 시작: 10줄을 지울 때마다 아이템이 실린 블록이 나온다. */
    public void startItemGame() {
        show(new GameScreen(this, application.newGame(GameMode.ITEM)));
        debugSetupHistory.clear();
    }

    /** 대전 모드 선택: 일반 / 아이템 / 시간제한 (R3-02), 컴퓨터 대전 (도전 과제 CH-1). */
    public List<MenuItem> battleModeItems() {
        return List.of(
                new MenuItem("일반 대전", () -> startBattle(GameMode.NORMAL)),
                new MenuItem("아이템 대전", () -> startBattle(GameMode.ITEM)),
                new MenuItem("시간제한 대전", this::showTimeLimits),
                new MenuItem("컴퓨터 대전", this::showComputerModes),
                new MenuItem("뒤로", this::showMenu));
    }

    /**
     * 진행 중인 「대성당 수호자 도전」. 메뉴로 나갔다 와도 이어서 하도록 프로그램이 실행되는 동안 기억한다.
     * 아직 시작하지 않았거나 클리어했으면 null.
     */
    private team.tetris.application.battle.GuardianRun guardianRun;

    /** 수호자 도전 메뉴: 진행 중이던 도전이 있으면 그 관문부터, 없거나 클리어했으면 처음부터. */
    public void showGuardianChallenge() {
        if (guardianRun == null || guardianRun.cleared()) {
            guardianRun = new team.tetris.application.battle.GuardianRun();
        }
        showGuardianStage(guardianRun);
    }

    /** 진행 상황을 버리고 첫 수호자부터 다시 시작한다. */
    public void restartGuardianChallenge() {
        guardianRun = null;
        showGuardianChallenge();
    }

    /** 수호자 도전의 지금 단계 소개 화면 (다 이겼으면 클리어 화면). */
    public void showGuardianStage(team.tetris.application.battle.GuardianRun run) {
        guardianRun = run;
        show(new team.tetris.ui.screen.GuardianScreen(this, run));
    }

    /** 지금 단계의 수호자와 대전을 시작한다. 사람은 1P, 수호자는 2P. 결과는 스코어보드에 남기지 않는다. */
    public void startGuardianStage(team.tetris.application.battle.GuardianRun run) {
        run.start();
        show(new BattleScreen(this, application.newLocalBattle(run.stage().mode(), null), run));
        debugSetupHistory.clear();
    }

    /** 대전 시작 카운트다운 길이. 0이면 카운트다운 없이 바로 시작한다 (테스트). */
    private long battleCountdownNanos = team.tetris.ui.effect.Countdown.DEFAULT_NANOS;

    public long battleCountdownNanos() {
        return battleCountdownNanos;
    }

    public void setBattleCountdownNanos(long nanos) {
        if (nanos < 0) {
            throw new IllegalArgumentException("Countdown must be non-negative");
        }
        battleCountdownNanos = nanos;
    }

    /** 컴퓨터 대전의 모드 선택: 일반 / 아이템 (고른 뒤 내가 할 쪽을 고른다), 수호자 다섯과 차례로 겨루는 수호자 도전. */
    public List<MenuItem> computerModeItems() {
        return List.of(
                new MenuItem("일반 대전", () -> showComputerSides(GameMode.NORMAL)),
                new MenuItem("아이템 대전", () -> showComputerSides(GameMode.ITEM)),
                new MenuItem("수호자 도전", this::showGuardianChallenge),
                new MenuItem("뒤로", this::showBattleModes));
    }

    public void showComputerModes() {
        show(new MenuScreen(this, "컴퓨터 대전", computerModeItems(), this::showBattleModes, 0));
    }

    /**
     * 컴퓨터 대전에서 내가 할 쪽. 1P는 왼쪽 보드와 1P 대전 키, 2P는 오른쪽 보드와 2P 대전 키를 쓴다. 로컬 대전이나
     * P2P에서 쓸 자리와 키로 미리 연습할 수 있다. 메뉴 상자가 좁아 키 이름은 게임 화면 아래에서 보여 준다.
     */
    public List<MenuItem> computerSideItems(GameMode mode) {
        return List.of(
                new MenuItem("1P · 왼쪽", () -> startComputerBattle(mode, BattlePlayer.ONE)),
                new MenuItem("2P · 오른쪽", () -> startComputerBattle(mode, BattlePlayer.TWO)),
                new MenuItem("뒤로", this::showComputerModes));
    }

    public void showComputerSides(GameMode mode) {
        show(new MenuScreen(this, "내 자리 선택", computerSideItems(mode), this::showComputerModes, 0));
    }

    /**
     * human 쪽은 사람이, 반대쪽은 컴퓨터가 조작하는 대전 (도전 과제 CH-1). 컴퓨터의 실력과 키를 누르는 간격은
     * 설정의 난이도를 따른다.
     */
    public void startComputerBattle(GameMode mode, BattlePlayer human) {
        show(new BattleScreen(this, application.newLocalBattle(mode, null), human.opponent()));
        debugSetupHistory.clear();
    }

    /** 시간제한 대전에서 고를 수 있는 시간 (안건 ⑪: 1·2·3분, 기본 2분). */
    public static final List<Duration> TIME_LIMITS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(2),
            Duration.ofMinutes(3));
    public static final Duration DEFAULT_TIME_LIMIT = Duration.ofMinutes(2);

    public void showBattleModes() {
        show(new MenuScreen(this, "대전 모드 선택", battleModeItems(), this::showMenu, 0));
    }

    /** 시간제한 대전의 시간 선택. 커서는 기본 2분에서 시작한다. */
    public List<MenuItem> timeLimitItems() {
        List<MenuItem> items = new java.util.ArrayList<>();
        for (Duration limit : TIME_LIMITS) {
            String label = limit.toMinutes() + "분" + (limit.equals(DEFAULT_TIME_LIMIT) ? " (기본)" : "");
            items.add(new MenuItem(label, () -> startBattle(GameMode.NORMAL, limit)));
        }
        items.add(new MenuItem("뒤로", this::showBattleModes));
        return items;
    }

    public void showTimeLimits() {
        show(new MenuScreen(this, "제한 시간 선택", timeLimitItems(), this::showBattleModes,
                TIME_LIMITS.indexOf(DEFAULT_TIME_LIMIT)));
    }

    /** 한 컴퓨터에서 두 명이 하는 대전 시작. 결과는 스코어보드에 기록하지 않는다. */
    public void startBattle(GameMode mode) {
        startBattle(mode, null);
    }

    /** timeLimit이 있으면 시간제한 대전 (R3-05). */
    public void startBattle(GameMode mode, Duration timeLimit) {
        show(new BattleScreen(this, application.newLocalBattle(mode, timeLimit)));
        debugSetupHistory.clear();
    }

    public Optional<DebugSession> debugSession() {
        return current instanceof GameScreen game && game.session() instanceof DebugSession debug
                ? Optional.of(debug) : Optional.empty();
    }

    public void startDebugSetup(DebugSetup setup) {
        var previous = debugSession().map(DebugSession::setup);
        openDebugSetup(setup);
        if (previous.isEmpty()) debugSetupHistory.clear();
        // 같은 설정으로 재시작하는 동작은 배치 이력에 쌓지 않는다.
        previous.filter(value -> !value.equals(setup)).ifPresent(debugSetupHistory::push);
    }

    public boolean canRestorePreviousDebugSetup() {
        return debugSession().isPresent() && !debugSetupHistory.isEmpty();
    }

    public boolean canUndoDebugPlacement() {
        return debugSession().map(DebugSession::canUndoPlacement).orElse(false);
    }

    public void undoDebugPlacement() {
        var previous = debugSession().filter(DebugSession::canUndoPlacement).orElse(null);
        if (previous == null) return;
        var started = application.newDebugGame(previous.setup(), previous.mode());
        previous.replayBeforeLastPlacement((DebugSession) started.session());
        if (previous.result().isEmpty()) previous.handle(team.tetris.application.GameCommand.QUIT_GAME);
        show(new GameScreen(this, started));
    }

    /** 직전에 적용했던 설정과 시드로 보드를 다시 생성한다. 게임 진행 중의 이동은 되돌리지 않는다. */
    public void restorePreviousDebugSetup() {
        if (!canRestorePreviousDebugSetup()) return;
        openDebugSetup(debugSetupHistory.peek());
        debugSetupHistory.pop();
    }

    private void openDebugSetup(DebugSetup setup) {
        GameMode mode = debugSession().map(DebugSession::mode).orElse(GameMode.ITEM);
        var started = application.newDebugGame(setup, mode);
        debugSession().filter(previous -> previous.result().isEmpty())
                .ifPresent(previous -> previous.handle(team.tetris.application.GameCommand.QUIT_GAME));
        show(new GameScreen(this, started));
    }

    /** 패널의 숫자 입력 중 누른 키나 대기 명령이 게임으로 새어 들어가지 않게 한다. */
    public void freezeDebugInput() {
        debugSession().ifPresent(debug -> debug.setFrozen(true));
        heldKeys.clear();
        ignoredUntilRelease.clear();
        lastPressedKey = null;
        if (current instanceof GameScreen game) game.clearPendingInput();
    }

    public void showSettings() {
        show(new SettingsScreen(this));
    }

    public void showScoreboard() {
        show(ScoreboardScreen.fromMenu(this, loadScores(GameMode.NORMAL, settings.difficulty())));
    }

    /** 게임 화면이 끝난 판의 결과를 넘긴다. */
    public void finishGame(GameResult result) {
        applyEnding(result, application.endings().begin(result));
    }

    public void retryEnding(GameResult result) {
        finishGame(result);
    }

    public EndGameView submitName(GameResult result, String name) {
        return application.endings().submitName(result.gameId(), name);
    }

    public void applyEnding(GameResult result, EndGameView view) {
        switch (view.stage()) {
            case RETURN_MENU -> showMenu();
            case NAME_REQUIRED, CHECKING -> show(new NameEntryScreen(this, result, view));
            case SHOW_SCOREBOARD -> show(ScoreboardScreen.afterGame(this, result, view));
        }
    }

    // ---- 설정·기록 ----

    /** 저장에 성공했을 때만 새 설정을 적용한다. */
    public void updateSettings(Settings next) throws StorageException {
        application.settings().update(next);
        applySettings(next);
    }

    public void resetSettings() throws StorageException {
        application.settings().reset();
        applySettings(application.settings().get());
    }

    public LoadResult<List<ScoreEntry>> loadScores(GameMode mode, Difficulty difficulty) {
        return application.scores().loadOrEmpty(mode, difficulty);
    }

    public void clearScores() throws StorageException {
        application.scores().clear();
    }

    private void applySettings(Settings next) {
        settings = next;
        notice = null;
        settingsListener.accept(next);
    }

    // ---- 루프·입력 전달 ----

    public void update(long elapsedNanos) {
        current.update(elapsedNanos);
    }

    public TextFrame render() {
        return current.render();
    }

    public void keyPressed(String key) {
        // 무시한 KEY_PRESSED에도 KEY_TYPED가 이어지므로 차단 여부를 확인하기 전에 기억한다.
        lastPressedKey = key;
        if (ignoredUntilRelease.contains(key)) {
            return; // 전환 전부터 누르고 있던 키의 OS 자동 반복
        }
        heldKeys.add(key);
        current.onKeyPressed(key);
    }

    public void keyReleased(String key) {
        heldKeys.remove(key);
        ignoredUntilRelease.remove(key);
        if (Objects.equals(lastPressedKey, key)) lastPressedKey = null;
        current.onKeyReleased(key);
    }

    public void charTyped(char character) {
        if (!ignoredUntilRelease.contains(lastPressedKey)) {
            current.onCharTyped(character);
        }
    }

    public void focusLost() {
        // 포커스가 없는 동안의 키 떼기는 전달되지 않으므로 눌림 상태를 모두 비운다.
        heldKeys.clear();
        ignoredUntilRelease.clear();
        lastPressedKey = null;
        current.onFocusLost();
    }

    /**
     * 지금 눌려 있는 키를 뗄 때까지 무시한다. 화면 전환 때 자동으로 부르며, 화면 안에서 확인 창처럼
     * 같은 키(Enter)로 다음 단계가 열리는 경우에도 부른다.
     */
    public void ignoreHeldKeys() {
        ignoredUntilRelease.addAll(heldKeys);
    }

    /** 현재 화면이 한글 등 조합 문자를 입력받는가 (OS 입력기를 켤지 결정). */
    public boolean acceptsTextInput() {
        return current.acceptsTextInput();
    }

    // ---- 종료 ----

    /** 창의 X 버튼. 기록이 저장되지 않은 화면이면 확인을 먼저 받는다. */
    public void requestExit() {
        if (current.allowsImmediateExit()) {
            exit();
        } else {
            current.onExitRequested();
        }
    }

    public void exit() {
        if (exited) {
            return;
        }
        debugSession().filter(debug -> debug.result().isEmpty())
                .ifPresent(debug -> debug.handle(team.tetris.application.GameCommand.QUIT_GAME));
        current.onLeave();
        exited = true;
        exitAction.run();
    }

    private void show(Screen next) {
        ignoreHeldKeys();
        if (current != null) current.onLeave();
        current = next;
        next.onEnter();
    }
}
