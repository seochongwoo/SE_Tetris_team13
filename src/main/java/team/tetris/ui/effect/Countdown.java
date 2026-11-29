package team.tetris.ui.effect;

import java.awt.Color;
import team.tetris.ui.render.Sprite;
import team.tetris.ui.render.TextFrame;

/**
 * 대전 시작 카운트다운 3·2·1 다음 GO!. 숫자마다 크게 튀어나왔다가 줄어든다. 카운트다운이 끝나면 화면은 대전을
 * 시작하고, GO! 글자는 시작한 뒤에도 잠깐 남았다가 사라진다. 길이가 0이면 카운트다운 없이 바로 시작한다.
 */
public final class Countdown {

    /** 숫자 하나가 보이는 시간. */
    public static final long STEP_NANOS = 700_000_000L;
    /** 기본 길이: 3·2·1. */
    public static final long DEFAULT_NANOS = 3 * STEP_NANOS;
    /** 시작한 뒤 GO!가 보이는 시간. */
    static final long GO_NANOS = 600_000_000L;
    private static final Color NUMBER = new Color(255, 225, 120);
    private static final Color GO = new Color(120, 255, 170);

    private long remainingNanos;
    private long goNanos;

    public Countdown(long totalNanos) {
        if (totalNanos < 0) {
            throw new IllegalArgumentException("Countdown must be non-negative");
        }
        remainingNanos = totalNanos;
        goNanos = totalNanos == 0 ? GO_NANOS : 0;
    }

    /** 아직 시작 전인가. */
    public boolean running() {
        return remainingNanos > 0;
    }

    public void advance(long elapsedNanos) {
        if (remainingNanos > 0) {
            long used = Math.min(remainingNanos, elapsedNanos);
            remainingNanos -= used;
            elapsedNanos -= used;
        }
        if (remainingNanos == 0) {
            goNanos = Math.min(GO_NANOS, goNanos + elapsedNanos);
        }
    }

    /** 지금 보여 줄 글자. 보여 줄 것이 없으면 null. */
    public String label() {
        if (remainingNanos > 0) {
            return Long.toString((remainingNanos + STEP_NANOS - 1) / STEP_NANOS);
        }
        return goNanos < GO_NANOS ? "GO!" : null;
    }

    /** (x, y)를 중심으로 큰 글자를 그린다. */
    public void draw(TextFrame frame, float x, float y) {
        String label = label();
        if (label == null) {
            return;
        }
        if (remainingNanos > 0) {
            float phase = 1 - ((remainingNanos - 1) % STEP_NANOS + 1) / (float) STEP_NANOS;
            float scale = phase < 0.15f ? 1.6f - 0.6f * (phase / 0.15f) : 1f;
            float alpha = phase > 0.8f ? 1 - (phase - 0.8f) / 0.2f * 0.6f : 1f;
            frame.addSprite(new Sprite.Text(label, x, y, 6f * scale, NUMBER, alpha));
        } else {
            float phase = goNanos / (float) GO_NANOS;
            frame.addSprite(new Sprite.Text(label, x, y, 5f + 2f * phase, GO, 1 - phase));
        }
    }
}
