package team.tetris.ui.screen;

import java.awt.Color;
import java.util.List;
import java.util.Objects;
import team.tetris.application.battle.GuardianRun;
import team.tetris.application.battle.GuardianStage;
import team.tetris.ui.ScreenRouter;
import team.tetris.ui.input.KeyNames;
import team.tetris.ui.render.MenuTheme;
import team.tetris.ui.render.Sprite;
import team.tetris.ui.render.TextFrame;

/**
 * 「대성당 수호자 도전」의 단계 소개와 클리어 화면. 위쪽에 수호자 수만큼 스테인드글라스 창을 그려 진행 상황을
 * 보여 준다: 이긴 수호자의 창은 빛나고, 지금 도전할 창은 깜빡이며, 남은 창은 어둡다. 모두 이기면 모든 창에 불이
 * 들어오고 빛 조각이 반짝인다.
 *
 * <p>Enter로 대전을 시작하고(클리어 화면에서는 메뉴로), Esc로 메뉴로 돌아간다.
 */
public final class GuardianScreen implements Screen {

    static final int WINDOW_TOP = 6;
    static final int WINDOW_HEIGHT = 4;
    static final int WINDOW_WIDTH = 4;
    static final int WINDOW_GAP = 3;
    /** 수호자마다 다른 창 색. 앞에서부터 쓴다. */
    private static final Color[] GLASS = {
            new Color(90, 150, 255), new Color(90, 210, 130), new Color(80, 215, 230),
            new Color(255, 190, 70), new Color(225, 80, 110)};
    private static final Color LEAD = new Color(30, 26, 40);
    private static final Color DARK = new Color(55, 55, 70);

    private final ScreenRouter router;
    private final GuardianRun run;
    private long clockNanos;
    private boolean wrongKey;

    public GuardianScreen(ScreenRouter router, GuardianRun run) {
        this.router = Objects.requireNonNull(router, "router");
        this.run = Objects.requireNonNull(run, "run");
    }

    public GuardianRun run() {
        return run;
    }

    @Override
    public void onKeyPressed(String key) {
        if (KeyNames.ENTER.equals(key)) {
            if (run.cleared()) {
                router.showMenu();
            } else {
                router.startGuardianStage(run);
            }
        } else if (KeyNames.ESCAPE.equals(key)) {
            router.showMenu();
        } else {
            wrongKey = true;
        }
    }

    @Override
    public void update(long elapsedNanos) {
        clockNanos += elapsedNanos;
    }

    @Override
    public TextFrame render() {
        var palette = router.palette();
        TextFrame frame = TextFrame.blank(palette.base());
        MenuTheme.panels(frame, clockNanos, 5, 21);
        frame.putCentered(1, "대성당 수호자 도전", palette.accentStyle());
        frame.putCentered(3, "도전 " + run.attempts() + "회 · 진행 시간 " + clock(run.playNanos()),
                palette.dimStyle());
        drawWindows(frame);
        if (run.cleared()) {
            drawClear(frame);
        } else {
            drawStage(frame, run.stage());
        }
        String hint = run.cleared() ? "Enter 메뉴로" : "Enter 도전 시작 · Esc 메뉴로";
        frame.putCentered(22, wrongKey ? "사용할 수 있는 키: Enter Esc" : hint,
                wrongKey ? palette.warningStyle() : palette.dimStyle());
        return frame;
    }

    private void drawStage(TextFrame frame, GuardianStage stage) {
        var palette = router.palette();
        frame.putCentered(12, "제 " + stage.number() + " 관문", palette.dimStyle());
        frame.putCentered(13, stage.name(), palette.accentStyle());
        frame.putCentered(15, stage.description(), palette.base());
        List<String> traits = stage.traits();
        frame.putCentered(17, String.join(" · ", traits.subList(0, 2)), palette.base());
        frame.putCentered(18, String.join(" · ", traits.subList(2, 4)), palette.base());
        if (traits.size() > 4) {
            frame.putCentered(19, traits.get(4), palette.warningStyle());
        }
    }

    private void drawClear(TextFrame frame) {
        var palette = router.palette();
        frame.putCentered(13, "대성당을 지켜냈습니다!", palette.accentStyle());
        frame.putCentered(15, "수호자 " + run.stages().size() + "명을 모두 이겼습니다", palette.base());
        frame.putCentered(17, "총 진행 시간 " + clock(run.playNanos()) + " · 도전 " + run.attempts() + "회",
                palette.base());
        // 창 주위로 빛 조각이 반짝인다. 시간마다 위치가 바뀌는 결정적 무늬라 테스트에서도 같다.
        float t = clockNanos / 1e9f;
        for (int i = 0; i < 40; i++) {
            float phase = (float) ((Math.sin(i * 12.9898 + t * (1.5 + i % 3)) + 1) / 2);
            float x = 4 + (i * 37 % 36);
            float y = WINDOW_TOP - 1 + (i * 17 % 8) + 0.5f;
            frame.addSprite(new Sprite.Square(x, y, 0.25f, i % 2 == 0 ? Color.WHITE : GLASS[i % GLASS.length],
                    phase));
        }
    }

    /** 수호자마다 창 하나. 창 아래에 번호를 쓴다. */
    private void drawWindows(TextFrame frame) {
        int count = run.stages().size();
        int total = count * WINDOW_WIDTH + (count - 1) * WINDOW_GAP;
        int left = (TextFrame.COLUMNS - total) / 2;
        float pulse = 0.55f + 0.45f * (float) Math.sin(clockNanos / 1e9 * 5);
        for (int i = 0; i < count; i++) {
            int x = left + i * (WINDOW_WIDTH + WINDOW_GAP);
            boolean lit = i < run.defeated();
            boolean current = !run.cleared() && i == run.defeated();
            Color glass = GLASS[i % GLASS.length];
            Color fill = lit ? glass : current ? glass.darker() : DARK;
            float alpha = current ? pulse : 1f;
            // 아치 모양 창: 위 한 줄은 좁게, 나머지는 넓게.
            frame.addSprite(new Sprite.Rect(x + 0.5f, WINDOW_TOP, WINDOW_WIDTH - 1, 1, 0, fill, alpha));
            frame.addSprite(new Sprite.Rect(x, WINDOW_TOP + 1, WINDOW_WIDTH, WINDOW_HEIGHT - 1, 0, fill, alpha));
            // 납 테두리와 십자 창살.
            frame.addSprite(new Sprite.Rect(x, WINDOW_TOP + 1, WINDOW_WIDTH, WINDOW_HEIGHT - 1, 0.15f, LEAD, 1f));
            frame.addSprite(new Sprite.Rect(x + WINDOW_WIDTH / 2f - 0.1f, WINDOW_TOP, 0.2f, WINDOW_HEIGHT, 0, LEAD,
                    1f));
            frame.addSprite(new Sprite.Rect(x, WINDOW_TOP + 2.4f, WINDOW_WIDTH, 0.15f, 0, LEAD, 1f));
            if (lit) {
                frame.addSprite(new Sprite.Rect(x - 0.3f, WINDOW_TOP - 0.3f, WINDOW_WIDTH + 0.6f,
                        WINDOW_HEIGHT + 0.6f, 0.12f, Color.WHITE, 0.5f));
            }
            var style = lit || current ? router.palette().accentStyle() : router.palette().dimStyle();
            frame.put(x + WINDOW_WIDTH / 2 - 1, WINDOW_TOP + WINDOW_HEIGHT + 1, Integer.toString(i + 1), style);
        }
    }

    /** 나노초를 m:ss로. */
    static String clock(long nanos) {
        long seconds = nanos / 1_000_000_000L;
        return seconds / 60 + ":" + String.format(java.util.Locale.ROOT, "%02d", seconds % 60);
    }
}
