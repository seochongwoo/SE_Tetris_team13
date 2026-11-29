package team.tetris.ui.screen;

import java.awt.Rectangle;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import team.tetris.application.GameCommand;
import team.tetris.application.GameResult;
import team.tetris.application.GameSession;
import team.tetris.application.GameSnapshot;
import team.tetris.application.GameStatus;
import team.tetris.application.debug.DebugSession;
import team.tetris.application.StartedGame;
import team.tetris.application.model.Settings;
import team.tetris.ui.ScreenRouter;
import team.tetris.ui.effect.BoardFrame;
import team.tetris.ui.effect.BoardFrames;
import team.tetris.ui.effect.BoardGeometry;
import team.tetris.ui.effect.Effects;
import team.tetris.ui.input.InputMapper;
import team.tetris.ui.input.KeyNames;
import team.tetris.ui.input.RepeatController;
import team.tetris.ui.render.Backdrop;
import team.tetris.ui.render.Renderer;
import team.tetris.ui.render.TextFrame;
import team.tetris.ui.render.TextRenderer;
import team.tetris.ui.render.palette.ColorPalette;

/**
 * 게임 화면. 키 입력을 명령 큐에 넣었다가 매 프레임 {@link #update}에서 세션 시간을 먼저 흘린 뒤
 * 큐에 쌓인 순서대로 세션에 전달한다 (개발 가이드의 시간·스레드 계약).
 * 삭제 연출 중의 게임 조작은 보관했다가 연출이 끝나면 먼저 전달한다.
 *
 * <p>일시정지 중에는 "재개 / 메뉴로 / 프로그램 종료" 메뉴를 띄운다. 일시정지 키뿐 아니라 게임 메뉴
 * 키(기본 Esc)도 같은 메뉴를 연다. 게임이 끝나면 잠시 GAME OVER를 보여준 뒤 종료 흐름으로 넘어간다.
 */
public final class GameScreen implements Screen {

    static final long GAME_OVER_DELAY_NANOS = 1_200_000_000L;
    /** 배경 조각을 그리지 않는 보드 영역 (테두리 포함, 격자 칸 단위). */
    static final Rectangle BOARD_AREA = new Rectangle(TextRenderer.BOARD_LEFT, TextRenderer.BOARD_TOP,
            TextRenderer.CELL_WIDTH * 10 + 2, 22);
    private static final String[] PAUSE_ITEMS = {"재개", "메뉴로", "프로그램 종료"};
    /** 메뉴 키(Esc)로 연 정지인가. 같은 메뉴지만 제목을 "게임 메뉴"로 보여 일시정지 키와 구분한다. */
    private boolean openedByMenuKey;
    private static final int RESUME_ITEM = 0;
    private static final int QUIT_ITEM = 1;

    private final ScreenRouter router;
    private final GameSession session;
    private final InputMapper keys;
    private final String pauseUpKey;
    private final String pauseDownKey;
    private final String pauseSelectKey;
    private final RepeatController repeats;
    private final Renderer renderer;
    private final ColorPalette palette;
    private final String settingsWarning;
    private final GameBanner banner;
    private final Deque<GameCommand> pending = new ArrayDeque<>();
    private final Deque<GameCommand> animationInput = new ArrayDeque<>();
    private long clockNanos;
    private long gameOverNanos;
    private int pauseCursor;
    private boolean finished;
    /** 화면 효과 (줄 삭제 파편, DOUBLE·TETRIS! 글자, 하드 드롭 잔상, 게임 오버 무너짐). 게임 진행과는 무관하다. */
    private final Effects effects = new Effects(EFFECT_SEED);
    static final long EFFECT_SEED = 13L;
    static final BoardGeometry BOARD_GEOMETRY = BoardGeometry.of(TextRenderer.BOARD_LEFT, TextRenderer.BOARD_TOP,
            10, 20);

    public GameScreen(ScreenRouter router, StartedGame started) {
        this(router, started, new RepeatController());
    }

    GameScreen(ScreenRouter router, StartedGame started, RepeatController repeats) {
        this.router = router;
        this.session = started.session();
        Settings settings = started.settings().value();
        this.keys = new InputMapper(settings);
        this.pauseUpKey = findPauseMenuKey(KeyNames.UP, "W", "F2");
        this.pauseDownKey = findPauseMenuKey(KeyNames.DOWN, "S", "F3");
        this.pauseSelectKey = findPauseMenuKey(KeyNames.ENTER, "SPACE", "F1");
        this.repeats = repeats;
        this.palette = ColorPalette.of(settings.colorBlindMode());
        this.renderer = new TextRenderer(palette, keys, session instanceof DebugSession);
        this.settingsWarning = started.settings().error().isPresent()
                ? "설정을 읽지 못해 기본값으로 진행합니다" : null;
        GameSnapshot start = session.snapshot();
        this.banner = new GameBanner(start.clearedLines(), start.level());
    }

    /** 이 화면이 진행 중인 세션 (테스트와 성능 측정용). */
    public GameSession session() {
        return session;
    }

    public void clearPendingInput() {
        pending.clear();
        animationInput.clear();
        repeats.releaseAll();
    }

    public int pauseCursor() {
        return pauseCursor;
    }

    @Override
    public void onKeyPressed(String key) {
        if (finished) {
            return;
        }
        switch (session.snapshot().status()) {
            case RUNNING -> pressDuringPlay(key);
            case PAUSED -> pressInPauseMenu(key);
            case GAME_OVER -> {
                if (KeyNames.ENTER.equals(key)) {
                    gameOverNanos = GAME_OVER_DELAY_NANOS;
                }
            }
            case ABORTED -> {
            }
        }
    }

    private void pressDuringPlay(String key) {
        Optional<GameCommand> mapped = keys.commandFor(key, GameStatus.RUNNING);
        if (mapped.isEmpty()) {
            return;
        }
        GameCommand command = mapped.get();
        if (!repeats.press(key, clockNanos, InputMapper.isRepeatable(command))) {
            return; // 떼지 않은 키가 다시 들어온 것 = OS 자동 반복이므로 무시 (반복은 직접 만든다)
        }
        if (command == GameCommand.QUIT_GAME || command == GameCommand.PAUSE) {
            openedByMenuKey = command == GameCommand.QUIT_GAME;
        }
        pending.add(command == GameCommand.QUIT_GAME ? GameCommand.PAUSE : command);
    }

    private void pressInPauseMenu(String key) {
        if (!repeats.press(key, clockNanos, false)) {
            return;
        }
        if (pauseSelectKey.equals(key)) {
            choosePauseItem();
            return;
        }
        // 사용자 지정 재개 키는 고정 메뉴 키보다 우선한다. 게임 메뉴 키도 재개로 처리한다.
        if (keys.commandFor(key, GameStatus.PAUSED).isPresent()) {
            pending.add(GameCommand.RESUME);
            return;
        }
        if (pauseUpKey.equals(key)) {
            pauseCursor = Math.floorMod(pauseCursor - 1, PAUSE_ITEMS.length);
        } else if (pauseDownKey.equals(key)) {
            pauseCursor = Math.floorMod(pauseCursor + 1, PAUSE_ITEMS.length);
        }
    }

    private String findPauseMenuKey(String... candidates) {
        // 일시정지 중 매핑되는 명령은 두 개이므로 세 후보 중 하나는 항상 비어 있다.
        for (String key : candidates) {
            if (keys.commandFor(key, GameStatus.PAUSED).isEmpty()) {
                return key;
            }
        }
        throw new IllegalStateException("일시정지 메뉴 조작 키가 없습니다");
    }

    private void choosePauseItem() {
        switch (pauseCursor) {
            case RESUME_ITEM -> pending.add(GameCommand.RESUME);
            case QUIT_ITEM -> pending.add(GameCommand.QUIT_GAME);
            default -> router.exit();
        }
    }

    @Override
    public void onKeyReleased(String key) {
        repeats.release(key);
    }

    @Override
    public void onFocusLost() {
        clearPendingInput();
        if (!finished && session.snapshot().status() == GameStatus.RUNNING) {
            openedByMenuKey = false;
            pending.add(GameCommand.PAUSE);
        }
    }

    @Override
    public void update(long elapsedNanos) {
        if (finished) {
            return;
        }
        clockNanos += elapsedNanos;
        session.update(elapsedNanos);
        if (session.snapshot().status() == GameStatus.RUNNING) {
            for (String key : repeats.due(clockNanos)) {
                keys.commandFor(key, GameStatus.RUNNING).filter(InputMapper::isRepeatable).ifPresent(pending::add);
            }
            if (session.snapshot().lineClearAnimation() == null) {
                // 이전 프레임에 보관한 조작을 이번 프레임의 새 입력보다 먼저 적용한다.
                while (!animationInput.isEmpty()) pending.addFirst(animationInput.removeLast());
            }
        }
        while (!pending.isEmpty()) {
            GameStatus before = session.snapshot().status();
            GameCommand command = pending.poll();
            if (before == GameStatus.RUNNING && session.snapshot().lineClearAnimation() != null
                    && command != GameCommand.PAUSE && command != GameCommand.RESUME
                    && command != GameCommand.QUIT_GAME) {
                animationInput.add(command);
                continue;
            }
            GameSnapshot beforeCommand = command == GameCommand.HARD_DROP ? session.snapshot() : null;
            session.handle(command);
            if (beforeCommand != null) {
                EffectEvents.hardDrop(effects, BOARD_GEOMETRY, beforeCommand, palette);
            }
            GameStatus after = session.snapshot().status();
            if (before != after && (before == GameStatus.PAUSED || after == GameStatus.PAUSED)) {
                // 일시정지 메뉴와 게임 사이에 이전 입력이 넘어가지 않도록 새로 눌러야 한다.
                clearPendingInput();
                router.ignoreHeldKeys();
            }
        }
        if (session.snapshot().status() != GameStatus.PAUSED) {
            pauseCursor = RESUME_ITEM;
        }
        GameSnapshot now = session.snapshot();
        if (now.status() == GameStatus.RUNNING) {
            banner.advance(elapsedNanos);
        }
        if (now.status() != GameStatus.PAUSED) {
            effects.watch(0, BOARD_GEOMETRY, BoardFrames.of(now, 0, now.status() == GameStatus.GAME_OVER
                    ? BoardFrame.Outcome.LOST : BoardFrame.Outcome.PLAYING, EffectEvents.colors(palette)), null);
            effects.update(elapsedNanos);
        }
        banner.observe(now.clearedLines(), now.level());

        Optional<GameResult> result = session.result();
        if (result.isEmpty()) {
            return;
        }
        clearPendingInput();
        // 재현 결과를 관찰하고 같은 프리셋을 다시 시작할 수 있도록 화면을 유지한다.
        if (session instanceof DebugSession && result.get().reason() == GameStatus.GAME_OVER) {
            return;
        }
        if (result.get().reason() == GameStatus.GAME_OVER && gameOverNanos < GAME_OVER_DELAY_NANOS) {
            gameOverNanos += elapsedNanos;
            if (gameOverNanos < GAME_OVER_DELAY_NANOS) {
                return;
            }
        }
        finished = true;
        router.finishGame(result.get());
    }

    @Override
    public TextFrame render() {
        GameSnapshot snapshot = session.snapshot();
        TextFrame frame = renderer.render(snapshot);
        frame.setBackdrop(Backdrop.drift(clockNanos, snapshot.level(), BOARD_AREA));
        if (settingsWarning != null) {
            frame.put(1, TextFrame.ROWS - 1, settingsWarning, palette.warningStyle());
        }
        if (snapshot.status() == GameStatus.RUNNING) {
            banner.draw(frame, palette);
        }
        if (snapshot.status() == GameStatus.PAUSED) {
            frame.shade();
            drawPauseMenu(frame);
        } else if (snapshot.status() == GameStatus.GAME_OVER) {
            frame.shade();
            drawGameOver(frame, snapshot.score());
        }
        if (snapshot.status() != GameStatus.PAUSED) {
            effects.draw(frame);
        }
        return frame;
    }

    /** 화면 효과 (테스트용). */
    Effects effects() {
        return effects;
    }

    private void drawPauseMenu(TextFrame frame) {
        // 보드 테두리와 같은 폭으로 덮어서 이중 테두리가 생기지 않게 한다.
        int left = TextRenderer.BOARD_LEFT;
        int width = 22;
        int top = 7;
        frame.box(left, top, width, 10, palette.borderStyle(), palette.base());
        frame.putCentered(left, left + width, top + 1, openedByMenuKey ? "게임 메뉴" : "일시정지", palette.accentStyle());
        for (int i = 0; i < PAUSE_ITEMS.length; i++) {
            int row = top + 3 + i;
            if (i == pauseCursor) {
                frame.fill(left + 1, row, width - 2, 1, palette.highlightStyle());
                frame.putCentered(left, left + width, row, "► " + PAUSE_ITEMS[i], palette.highlightStyle());
            } else {
                frame.putCentered(left, left + width, row, PAUSE_ITEMS[i], palette.base());
            }
        }
        frame.putCentered(left, left + width, top + 7,
                KeyNames.display(pauseUpKey) + "/" + KeyNames.display(pauseDownKey) + " 이동", palette.dimStyle());
        frame.putCentered(left, left + width, top + 8, KeyNames.display(pauseSelectKey) + " 선택", palette.dimStyle());
    }

    private void drawGameOver(TextFrame frame, long score) {
        int left = TextRenderer.BOARD_LEFT + 2;
        int width = 18;
        int top = 9;
        frame.box(left, top, width, 5, palette.borderStyle(), palette.base());
        frame.putCentered(left, left + width, top + 1, "GAME OVER", palette.warningStyle());
        frame.putCentered(left, left + width, top + 2, "점수 " + score, palette.base());
        frame.putCentered(left, left + width, top + 3,
                session instanceof DebugSession ? "패널에서 재시작" : "Enter 계속", palette.dimStyle());
    }
}
