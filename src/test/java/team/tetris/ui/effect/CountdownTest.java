package team.tetris.ui.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import team.tetris.ui.render.Sprite;
import team.tetris.ui.render.TextFrame;
import team.tetris.ui.render.TextStyle;

/** 대전 시작 카운트다운 3·2·1·GO!. */
class CountdownTest {

    private static Sprite.Text drawn(Countdown countdown) {
        TextFrame frame = new TextFrame(78, 25, new TextStyle(Color.WHITE, Color.BLACK, false));
        countdown.draw(frame, 39, 11);
        return frame.sprites().isEmpty() ? null : (Sprite.Text) frame.sprites().get(0);
    }

    @Test
    void countsThreeTwoOneThenShowsGoForAMomentAfterStarting() {
        Countdown countdown = new Countdown(Countdown.DEFAULT_NANOS);
        List<String> seen = new ArrayList<>();
        assertTrue(countdown.running());
        for (int i = 0; i < 200 && countdown.label() != null; i++) {
            String label = countdown.label();
            if (seen.isEmpty() || !seen.get(seen.size() - 1).equals(label)) {
                seen.add(label);
            }
            assertEquals(label, drawn(countdown).text());
            countdown.advance(16_000_000L);
        }
        assertEquals(List.of("3", "2", "1", "GO!"), seen);
        assertFalse(countdown.running());
        assertNull(drawn(countdown));
    }

    @Test
    void eachNumberPopsInLargeAndGoFadesOut() {
        Countdown countdown = new Countdown(Countdown.DEFAULT_NANOS);
        countdown.advance(10_000_000L);
        float popped = drawn(countdown).height();
        countdown.advance(300_000_000L);
        assertTrue(drawn(countdown).height() < popped, "튀어나온 뒤 줄어든다");

        countdown.advance(Countdown.DEFAULT_NANOS);
        assertEquals("GO!", countdown.label());
        assertTrue(drawn(countdown).alpha() < 1, "시작한 뒤 남은 시간만큼 GO!가 흐려진다");
    }

    @Test
    void aZeroLengthCountdownStartsAtOnceWithoutGo() {
        Countdown none = new Countdown(0);
        assertFalse(none.running());
        assertNull(none.label());
        assertNull(drawn(none));
        assertThrows(IllegalArgumentException.class, () -> new Countdown(-1));
    }
}
