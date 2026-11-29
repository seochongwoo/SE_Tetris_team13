package team.tetris.ui;

import java.util.List;
import java.util.Random;
import java.util.function.Supplier;
import team.tetris.application.ApplicationContext;
import team.tetris.application.EndGameCoordinator;
import team.tetris.application.ScoreboardService;
import team.tetris.application.SettingsService;
import team.tetris.application.SinglePlayerSession;
import team.tetris.application.StartedGame;
import team.tetris.application.battle.BattlePlayer;
import team.tetris.application.battle.LocalBattleSession;
import team.tetris.application.battle.StartedBattle;
import team.tetris.application.ScorePolicy;
import team.tetris.application.SpeedPolicy;
import team.tetris.application.model.GameMode;
import team.tetris.application.model.Settings;
import team.tetris.application.port.ScoreRepository;
import team.tetris.application.port.SettingsRepository;
import team.tetris.core.PlayerEngine;
import team.tetris.core.TetrominoType;
import team.tetris.core.item.ItemKind;
import team.tetris.core.rule.ItemPieceSource;
import team.tetris.core.rule.PieceGenerator;
import team.tetris.core.rule.PieceSource;
import team.tetris.core.rule.PlainPieceSource;
import team.tetris.core.rule.SevenBagGenerator;
import team.tetris.core.rule.SharedPieceSequence;
import team.tetris.storage.memory.InMemoryScoreRepository;
import team.tetris.storage.memory.InMemorySettingsRepository;
import team.tetris.ui.input.KeyNames;
import team.tetris.ui.screen.GameScreen;

/**
 * UI 테스트용 ApplicationContext. 파일 대신 메모리 저장소를 쓰고, 블록 생성기를 바꿔 끼워
 * 게임 진행을 결정적으로 재현할 수 있다. 라우터를 만들면 종료 요청 횟수와 적용된 설정을 기록한다.
 */
public final class TestApplication implements ApplicationContext {

    /** 약 60fps의 한 프레임. */
    public static final long FRAME = 16_000_000L;

    private final SettingsService settings;
    private final ScoreboardService scores;
    private final EndGameCoordinator endings;
    private Supplier<PieceGenerator> generators = () -> new SevenBagGenerator(42L);
    private List<ItemKind> itemKinds = List.of();
    private Supplier<team.tetris.application.network.P2pLobby> lobbies;
    private int exits;
    private Settings applied;

    public TestApplication() {
        this(new InMemorySettingsRepository(), new InMemoryScoreRepository());
    }

    public TestApplication(SettingsRepository settingsRepository, ScoreRepository scoreRepository) {
        this.settings = new SettingsService(settingsRepository);
        this.scores = new ScoreboardService(scoreRepository);
        this.endings = new EndGameCoordinator(scores);
    }

    /** 아이템 모드에 등장할 아이템을 정한다 (기본은 아이템 없음). */
    public TestApplication withItems(ItemKind... kinds) {
        itemKinds = List.of(kinds);
        return this;
    }

    /** 모든 게임이 type 블록만 내놓도록 한다. */
    public TestApplication withPieces(TetrominoType type) {
        generators = () -> constant(type);
        return this;
    }

    @Override
    public SettingsService settings() {
        return settings;
    }

    @Override
    public ScoreboardService scores() {
        return scores;
    }

    @Override
    public EndGameCoordinator endings() {
        return endings;
    }

    @Override
    public StartedGame newGame(GameMode mode) {
        var loaded = settings.loadOrDefault();
        var difficulty = loaded.value().difficulty();
        PieceSource pieces = new PlainPieceSource(generators.get());
        if (mode == GameMode.ITEM) {
            pieces = new ItemPieceSource(pieces, itemKinds, new Random(7L));
        }
        return new StartedGame(new SinglePlayerSession(new PlayerEngine(10, 20, pieces),
                new ScorePolicy(), new SpeedPolicy(difficulty), mode, difficulty), loaded);
    }

    /** 로컬 대전: 두 플레이어가 같은 생성기 순서를 나눠 읽는다 (실제 조립과 같은 방식). */
    @Override
    public StartedBattle newLocalBattle(GameMode mode, java.time.Duration timeLimit) {
        var loaded = settings.loadOrDefault();
        var difficulty = loaded.value().difficulty();
        var sequence = new SharedPieceSequence(generators.get());
        var readers = new java.util.EnumMap<BattlePlayer, PieceGenerator>(BattlePlayer.class);
        for (BattlePlayer player : BattlePlayer.values()) {
            readers.put(player, sequence.newReader());
        }
        var session = new LocalBattleSession(10, (player, incoming) -> {
            PieceSource pieces = new PlainPieceSource(readers.get(player));
            if (mode == GameMode.ITEM) {
                pieces = new ItemPieceSource(pieces, itemKinds, new Random(7L + player.ordinal()));
            }
            return new PlayerEngine(10, 20, pieces, incoming);
        }, new ScorePolicy(), new SpeedPolicy(difficulty), mode, difficulty, timeLimit);
        return new StartedBattle(session, loaded);
    }

    /** 대전 카운트다운은 끈다 (기존 테스트는 시작하자마자 조작한다). 카운트다운 테스트는 다시 켠다. */
    public ScreenRouter router() {
        ScreenRouter router = new ScreenRouter(this, settings.loadOrDefault(), () -> exits++, next -> applied = next);
        router.setBattleCountdownNanos(0);
        return router;
    }

    public TestApplication withP2pLobbies(Supplier<team.tetris.application.network.P2pLobby> lobbies) {
        this.lobbies = lobbies;
        return this;
    }

    @Override public team.tetris.application.network.P2pLobby newP2pLobby() {
        return lobbies.get();
    }

    @Override public team.tetris.application.network.P2pMatch newP2pMatch(team.tetris.application.network.P2pLobby.StartedMatch started) {
        return team.tetris.application.network.P2pMatchTestSupport.match(started, null);
    }

    public int exits() {
        return exits;
    }

    public Settings applied() {
        return applied;
    }

    public static PieceGenerator constant(TetrominoType type) {
        return new PieceGenerator() {
            @Override
            public TetrominoType next() {
                return type;
            }

            @Override
            public TetrominoType peek() {
                return type;
            }
        };
    }

    /** 키를 한 번 눌렀다 뗀다. 실제 사용자처럼 떼야 다음 화면에서 같은 키가 다시 인식된다. */
    public static void tap(ScreenRouter router, String key) {
        router.keyPressed(key);
        router.keyReleased(key);
    }

    /** 게임 화면에서 하드드롭만 반복해 게임을 끝내고, GAME OVER 대기를 Enter로 넘긴다. */
    public static void playUntilGameOver(ScreenRouter router) {
        GameScreen game = (GameScreen) router.current();
        for (int i = 0; i < 200 && game.session().result().isEmpty(); i++) {
            tap(router, "SPACE");
            router.update(FRAME);
        }
        router.keyPressed(KeyNames.ENTER);
        router.update(FRAME); // 다음 화면으로 넘어간 뒤에 Enter를 뗀다
        router.keyReleased(KeyNames.ENTER);
    }
}
