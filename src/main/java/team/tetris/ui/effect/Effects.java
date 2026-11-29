package team.tetris.ui.effect;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import team.tetris.core.Position;
import team.tetris.ui.effect.BoardFrame.Burst;
import team.tetris.ui.effect.BoardFrame.Outcome;
import team.tetris.ui.render.Sprite;
import team.tetris.ui.render.TextFrame;

/**
 * 화면 효과 묶음. 화면은 프레임마다 보드 요약({@link #watch})을 건네고, 시간을 흘린 뒤({@link #update})
 * 그릴 프레임에 효과를 얹는다({@link #draw}). 효과는 화면에만 그리며 게임 판정과 시간에는 영향을 주지 않는다.
 *
 * <ul>
 *   <li>줄 삭제: 지운 칸이 스테인드글라스 조각처럼 깨져 튄다. 2·3·4줄 이상이면 DOUBLE·TRIPLE·TETRIS! 글자와
 *       화면 흔들림. 아이템이 줄과 상관없이 지운 칸이 모여 있으면 충격파 고리와 번쩍임(폭탄).</li>
 *   <li>하드 드롭: 출발 칸에서 착지 칸까지 빛줄기 잔상, 착지 먼지, 짧은 흔들림.</li>
 *   <li>대전 공격: 받을 줄이 늘면 공격한 보드에서 빛나는 구슬이 받을 줄 상자로 날아간다. 받을 줄이 보드로
 *       올라오면 그 보드 테두리가 붉게 번쩍인다.</li>
 *   <li>결과: 이긴 보드에는 꽃가루, 진 보드는 블록이 아래 줄부터 무너져 내린다.</li>
 *   <li>위험: 블록이 높이 쌓이면 보드 테두리가 붉게 맥박친다.</li>
 * </ul>
 *
 * <p>난수는 생성할 때 받은 seed로만 정해 같은 입력이면 같은 효과가 나온다(테스트 재현). 조각 수는
 * {@link #MAX_PARTICLES}개로 제한해 한 프레임 그리기 시간이 늘어나지 않게 한다. 번쩍임은 눈에 부담이 없도록
 * 반투명하게만 쓴다.
 */
public final class Effects {

    public static final int MAX_PARTICLES = 600;
    /** 이만큼 쌓이면 위험 경고. */
    public static final int DANGER_HEIGHT = 15;
    static final long POPUP_NANOS = 1_100_000_000L;
    static final long DROP_TRAIL_NANOS = 220_000_000L;
    static final long PROJECTILE_NANOS = 480_000_000L;
    static final long FLASH_NANOS = 350_000_000L;
    static final long RING_NANOS = 450_000_000L;
    /** 줄 삭제 연출의 흰색 강조 뒤에 깨지도록 조각을 늦게 띄운다 ({@code LineClearAnimation.FLASH_NANOS}). */
    static final float SHATTER_DELAY = 0.06f;
    private static final float MAX_SHAKE = 0.6f;

    private static final Color GLINT = new Color(255, 255, 255);
    private static final Color DOUBLE_COLOR = new Color(120, 220, 255);
    private static final Color TRIPLE_COLOR = new Color(255, 210, 80);
    private static final Color DANGER = new Color(255, 60, 60);
    private static final Color HIT = new Color(255, 80, 70);
    private static final Color BLAST = new Color(255, 170, 60);
    private static final Color ORB = new Color(255, 245, 200);
    private static final Color DUST = new Color(225, 225, 235);

    private final Random random;
    private final List<Particle> particles = new ArrayList<>();
    private final List<Popup> popups = new ArrayList<>();
    private final List<Flash> flashes = new ArrayList<>();
    private final List<Ring> rings = new ArrayList<>();
    private final List<Projectile> projectiles = new ArrayList<>();
    private final Map<Integer, Watched> watched = new HashMap<>();
    private long clockNanos;
    private float shake;

    public Effects(long seed) {
        random = new Random(seed);
    }

    /** 지금 보이는 효과가 하나라도 있는가 (위험 경고 맥박은 빼고). */
    public boolean active() {
        return !particles.isEmpty() || !popups.isEmpty() || !flashes.isEmpty() || !rings.isEmpty()
                || !projectiles.isEmpty() || shake > 0.01f;
    }

    /** 살아 있는 조각 수 (테스트와 성능 확인용). */
    public int particleCount() {
        return particles.size();
    }

    // ---- 사건 알아내기 ----

    /**
     * 보드 id의 이번 프레임 요약. 직전 요약과 비교해 효과를 띄운다. 첫 요약은 비교 대상이 없으므로 기억만 한다.
     *
     * @param attacker 이 보드를 공격하는 상대 보드 (대전), 없으면 null
     */
    public void watch(int id, BoardGeometry geometry, BoardFrame now, BoardGeometry attacker) {
        Objects.requireNonNull(geometry, "geometry");
        Objects.requireNonNull(now, "now");
        Watched before = watched.put(id, new Watched(geometry, now));
        if (before == null) {
            return;
        }
        BoardFrame last = before.frame;
        boolean newAnimation = now.animationElapsed() >= 0
                && (last.animationElapsed() < 0 || now.animationElapsed() < last.animationElapsed());
        int lines = now.clearedLines() - last.clearedLines();
        if (newAnimation) {
            shatter(geometry, now.removed(), now.rowsCleared());
        } else if (lines > 0 && now.removed().isEmpty()) {
            // 연출 정보가 없는 보드 (P2P): 쌓인 높이 근처에 빛 조각을 뿌린다.
            sparkleBand(geometry, now.stackHeight(), lines);
        }
        if (lines >= 2 && (newAnimation || now.animationElapsed() < 0)) {
            clearPopup(geometry, lines);
        }
        if (now.pending() > last.pending() && attacker != null) {
            projectiles.add(new Projectile(attacker.middleX(), attacker.middleY(), geometry.pendingX(),
                    geometry.pendingY(), 0));
        }
        if (now.pending() < last.pending() && now.stackHeight() > last.stackHeight()) {
            flashes.add(new Flash(geometry.innerLeft() - 1, geometry.innerTop() - 1, geometry.innerWidth() + 2,
                    geometry.innerHeight() + 2, 0.4f, HIT, 0.75f, 0));
            addShake(0.2f);
        }
        if (last.outcome() == Outcome.PLAYING && now.outcome() == Outcome.WON) {
            confetti(geometry);
        } else if (last.outcome() == Outcome.PLAYING && now.outcome() == Outcome.LOST) {
            collapse(geometry, now.cells().get());
        }
    }

    /** 이 보드 id를 더는 지켜보지 않는다 (새 판을 시작할 때). */
    public void forget(int id) {
        watched.remove(id);
    }

    /**
     * 하드 드롭. from은 누르기 직전 블록 칸, to는 착지 칸(보드 좌표). 같은 칸 순서로 짝을 지어 빛줄기를 긋는다.
     */
    public void hardDrop(BoardGeometry geometry, Collection<Position> from, Collection<Position> to, Color color) {
        List<Position> starts = new ArrayList<>(from);
        List<Position> ends = new ArrayList<>(to);
        if (starts.size() != ends.size() || starts.isEmpty()) {
            return;
        }
        Set<Integer> columns = new HashSet<>();
        int bottom = Integer.MIN_VALUE;
        for (int i = 0; i < starts.size(); i++) {
            Position start = starts.get(i);
            Position end = ends.get(i);
            if (end.y() <= start.y() || !columns.add(start.x())) {
                continue;
            }
            float top = geometry.centerY(Math.max(0, start.y())) - 0.5f;
            float height = geometry.centerY(end.y()) - 0.5f - top;
            if (height > 0) {
                flashes.add(new Flash(geometry.centerX(start.x()) - 0.6f, top, 1.2f, height, 0f, color, 0.55f,
                        0, DROP_TRAIL_NANOS));
            }
        }
        for (Position end : ends) {
            bottom = Math.max(bottom, end.y());
        }
        for (Position end : ends) {
            if (end.y() == bottom && bottom >= 0) {
                for (int i = 0; i < 3; i++) {
                    float vx = (random.nextFloat() - 0.5f) * 10f;
                    particles.add(new Particle(geometry.centerX(end.x()), geometry.centerY(end.y()) + 0.5f, vx,
                            -1.5f - random.nextFloat() * 2f, 0.22f, DUST, 0.35f + random.nextFloat() * 0.2f, 0, 6f));
                }
            }
        }
        addShake(0.12f);
    }

    /** 보드 위에 큰 글자를 띄운다 (수호자의 특수 능력 이름 등). */
    public void announce(BoardGeometry geometry, String text, Color color) {
        popups.add(new Popup(Objects.requireNonNull(text, "text"), geometry.middleX(),
                geometry.innerTop() + geometry.innerHeight() * 0.3f, 1.8f, geometry.innerWidth() - 2,
                Objects.requireNonNull(color, "color"), false, 0));
        addShake(0.2f);
    }

    // ---- 효과 만들기 ----

    private void shatter(BoardGeometry geometry, List<Burst> removed, List<Integer> rowsCleared) {
        List<Burst> loose = new ArrayList<>();
        for (Burst burst : removed) {
            // 가운데에서 양쪽으로 지워지는 줄 삭제 연출에 맞춰 가운데 칸부터 깨진다.
            float fromMiddle = Math.abs(burst.x() - (geometry.width() - 1) / 2f) / (geometry.width() / 2f);
            float delay = rowsCleared.contains(burst.y()) ? SHATTER_DELAY + 0.22f * fromMiddle : 0f;
            if (!rowsCleared.contains(burst.y())) {
                loose.add(burst);
            }
            for (int i = 0; i < 3; i++) {
                Color color = i == 2 ? lighter(burst.color()) : burst.color();
                particles.add(new Particle(geometry.centerX(burst.x()) + (random.nextFloat() - 0.5f) * 1.4f,
                        geometry.centerY(burst.y()) + (random.nextFloat() - 0.5f) * 0.7f,
                        (random.nextFloat() - 0.5f) * 18f, -5f - random.nextFloat() * 10f,
                        0.3f + random.nextFloat() * 0.35f, color, 0.9f + random.nextFloat() * 0.5f, -delay, 30f)
                        .floor(bottomOf(geometry)));
            }
            if (random.nextInt(3) == 0) {
                particles.add(new Particle(geometry.centerX(burst.x()), geometry.centerY(burst.y()),
                        (random.nextFloat() - 0.5f) * 10f, -9f - random.nextFloat() * 6f, 0.16f, GLINT,
                        0.5f + random.nextFloat() * 0.3f, -delay, 20f).floor(bottomOf(geometry)));
            }
        }
        if (loose.size() >= 3) {
            explode(loose, geometry);
        }
        trimParticles();
    }

    /** 아이템이 줄과 상관없이 한 곳에서 지운 칸 (폭탄 등): 충격파 고리, 번쩍임, 강한 흔들림. */
    private void explode(List<Burst> loose, BoardGeometry geometry) {
        float x = 0;
        float y = 0;
        for (Burst burst : loose) {
            x += geometry.centerX(burst.x());
            y += geometry.centerY(burst.y());
        }
        x /= loose.size();
        y /= loose.size();
        rings.add(new Ring(x, y, BLAST, 0));
        flashes.add(new Flash(geometry.innerLeft(), geometry.innerTop(), geometry.innerWidth(),
                geometry.innerHeight(), 0f, BLAST, 0.22f, 0, FLASH_NANOS));
        addShake(0.5f);
    }

    private void sparkleBand(BoardGeometry geometry, int stackHeight, int lines) {
        float y = geometry.innerTop() + geometry.innerHeight() - Math.max(1, stackHeight) - 0.5f;
        for (int i = 0; i < 18 * lines; i++) {
            Color color = Color.getHSBColor(random.nextFloat(), 0.5f, 1f);
            particles.add(new Particle(geometry.innerLeft() + random.nextFloat() * geometry.innerWidth(),
                    y + random.nextFloat() * lines, (random.nextFloat() - 0.5f) * 10f, -2f - random.nextFloat() * 6f,
                    0.25f + random.nextFloat() * 0.2f, color, 0.7f + random.nextFloat() * 0.4f, 0, 22f));
        }
        trimParticles();
    }

    private void clearPopup(BoardGeometry geometry, int lines) {
        String text = lines == 2 ? "DOUBLE" : lines == 3 ? "TRIPLE" : "TETRIS!";
        Color color = lines == 2 ? DOUBLE_COLOR : TRIPLE_COLOR;
        popups.add(new Popup(text, geometry.middleX(), geometry.innerTop() + geometry.innerHeight() * 0.38f,
                lines >= 4 ? 2.6f : 2.1f, geometry.innerWidth() - 2, color, lines >= 4, 0));
        addShake(lines >= 4 ? 0.45f : lines == 3 ? 0.25f : 0.15f);
    }

    private void confetti(BoardGeometry geometry) {
        for (int i = 0; i < 140; i++) {
            Color color = Color.getHSBColor(random.nextFloat(), 0.75f, 1f);
            particles.add(new Particle(geometry.innerLeft() + random.nextFloat() * geometry.innerWidth(),
                    geometry.innerTop() - 1 + random.nextFloat() * 2, (random.nextFloat() - 0.5f) * 4f,
                    1f + random.nextFloat() * 3f, 0.3f + random.nextFloat() * 0.2f, color,
                    2.0f + random.nextFloat() * 1.0f, -random.nextFloat() * 1.0f, 2.5f).floor(bottomOf(geometry)));
        }
        trimParticles();
    }

    private void collapse(BoardGeometry geometry, List<Burst> cells) {
        for (Burst cell : cells) {
            float delay = (geometry.height() - 1 - cell.y()) * 0.035f;
            particles.add(new Particle(geometry.centerX(cell.x()), geometry.centerY(cell.y()),
                    (random.nextFloat() - 0.5f) * 3f, -random.nextFloat() * 2f, 0.85f, darker(cell.color()),
                    1.6f, -delay, 26f).floor(bottomOf(geometry)));
        }
        addShake(0.3f);
        trimParticles();
    }

    private void addShake(float amount) {
        shake = Math.min(MAX_SHAKE, Math.max(shake, amount));
    }

    private void trimParticles() {
        while (particles.size() > MAX_PARTICLES) {
            particles.remove(0);
        }
    }

    // ---- 시간 ----

    public void update(long elapsedNanos) {
        if (elapsedNanos < 0) {
            throw new IllegalArgumentException("Elapsed time must be non-negative");
        }
        clockNanos += elapsedNanos;
        float dt = elapsedNanos / 1e9f;
        for (Iterator<Particle> it = particles.iterator(); it.hasNext(); ) {
            Particle p = it.next();
            p.age += dt;
            if (p.age > 0) {
                p.vy += p.gravity * dt;
                p.x += p.vx * dt;
                p.y += p.vy * dt;
            }
            if (p.age >= p.life || p.y > p.floor) {
                it.remove();
            }
        }
        popups.removeIf(popup -> (popup.ageNanos += elapsedNanos) >= POPUP_NANOS);
        flashes.removeIf(flash -> (flash.ageNanos += elapsedNanos) >= flash.lifeNanos);
        rings.removeIf(ring -> (ring.ageNanos += elapsedNanos) >= RING_NANOS);
        for (Iterator<Projectile> it = projectiles.iterator(); it.hasNext(); ) {
            Projectile shot = it.next();
            shot.ageNanos += elapsedNanos;
            if (shot.ageNanos >= PROJECTILE_NANOS) {
                it.remove();
                arrive(shot);
            } else {
                float[] at = shot.position();
                for (int i = 0; i < 2; i++) {
                    particles.add(new Particle(at[0] + (random.nextFloat() - 0.5f) * 0.8f,
                            at[1] + (random.nextFloat() - 0.5f) * 0.5f, (random.nextFloat() - 0.5f) * 3f,
                            (random.nextFloat() - 0.5f) * 1.5f, 0.2f + random.nextFloat() * 0.2f,
                            i == 0 ? ORB : BLAST, 0.35f, 0, 0f));
                }
            }
        }
        shake *= (float) Math.exp(-dt * 9);
        if (shake < 0.01f) {
            shake = 0;
        }
        trimParticles();
    }

    /** 구슬이 받을 줄 상자에 닿음: 붉은 고리와 불꽃. */
    private void arrive(Projectile shot) {
        rings.add(new Ring(shot.toX, shot.toY, HIT, 0));
        for (int i = 0; i < 16; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            float speed = 3f + random.nextFloat() * 4f;
            particles.add(new Particle(shot.toX, shot.toY, (float) Math.cos(angle) * speed * 2,
                    (float) Math.sin(angle) * speed, 0.2f, i % 2 == 0 ? ORB : HIT, 0.4f, 0, 4f));
        }
    }

    // ---- 그리기 ----

    /** 지금 효과를 frame에 얹는다. 화면이 프레임을 다 그린 뒤 마지막에 부른다. */
    public void draw(TextFrame frame) {
        float t = clockNanos / 1e9f;
        for (Watched board : watched.values()) {
            if (board.frame.outcome() == Outcome.PLAYING && board.frame.stackHeight() >= DANGER_HEIGHT) {
                BoardGeometry g = board.geometry;
                float pulse = 0.35f + 0.3f * (float) Math.sin(t * 7);
                frame.addSprite(new Sprite.Rect(g.innerLeft() - 1, g.innerTop() - 1, g.innerWidth() + 2,
                        g.innerHeight() + 2, 0.22f, DANGER, pulse));
            }
        }
        for (Flash flash : flashes) {
            float progress = flash.ageNanos / (float) flash.lifeNanos;
            frame.addSprite(new Sprite.Rect(flash.x, flash.y, flash.width, flash.height, flash.thickness, flash.color,
                    flash.alpha * (1 - progress)));
        }
        for (Ring ring : rings) {
            float progress = ring.ageNanos / (float) RING_NANOS;
            frame.addSprite(new Sprite.Ring(ring.x, ring.y, 0.5f + 3.5f * progress, 0.35f * (1 - progress) + 0.05f,
                    ring.color, 1 - progress));
        }
        for (Particle p : particles) {
            if (p.age < 0) {
                continue;
            }
            float fade = p.age < p.life * 0.6f ? 1f : 1 - (p.age - p.life * 0.6f) / (p.life * 0.4f);
            frame.addSprite(new Sprite.Square(p.x, p.y, p.size, p.color, fade));
        }
        for (Projectile shot : projectiles) {
            float[] at = shot.position();
            frame.addSprite(new Sprite.Square(at[0], at[1], 1.8f, HIT, 0.18f));
            frame.addSprite(new Sprite.Square(at[0], at[1], 1.2f, BLAST, 0.45f));
            frame.addSprite(new Sprite.Square(at[0], at[1], 0.7f, ORB, 1f));
        }
        for (Popup popup : popups) {
            float s = popup.ageNanos / 1e9f;
            float scale = s < 0.12f ? 0.4f + 0.8f * (s / 0.12f) : s < 0.22f ? 1.2f - 0.2f * ((s - 0.12f) / 0.1f) : 1f;
            float alpha = popup.ageNanos < POPUP_NANOS * 0.7f ? 1f
                    : 1 - (popup.ageNanos - POPUP_NANOS * 0.7f) / (POPUP_NANOS * 0.3f);
            Color color = popup.rainbow ? Color.getHSBColor((t * 1.5f) % 1f, 0.6f, 1f) : popup.color;
            frame.addSprite(new Sprite.Text(popup.text, popup.x, popup.y - s * 1.2f, popup.height * scale,
                    popup.maxWidth * scale, color, alpha));
        }
        if (shake > 0) {
            frame.setShake((float) Math.sin(t * 55) * shake * 2, (float) Math.cos(t * 47) * shake);
        }
    }

    /** 보드 안쪽 맨 아래 행. 이보다 아래로 떨어진 조각은 지운다. */
    private static float bottomOf(BoardGeometry geometry) {
        return geometry.innerTop() + geometry.innerHeight();
    }

    private static Color lighter(Color color) {
        return new Color((color.getRed() + 255) / 2, (color.getGreen() + 255) / 2, (color.getBlue() + 255) / 2);
    }

    private static Color darker(Color color) {
        return new Color(color.getRed() * 3 / 5, color.getGreen() * 3 / 5, color.getBlue() * 3 / 5);
    }

    // ---- 효과 상태 ----

    private record Watched(BoardGeometry geometry, BoardFrame frame) {
    }

    /** 도트 하나. 속도는 초당 칸(가로는 열, 세로는 행), age가 음수인 동안은 아직 나타나지 않는다. */
    private static final class Particle {
        float x;
        float y;
        float vx;
        float vy;
        final float size;
        final Color color;
        final float life;
        float age;
        final float gravity;
        /** 이 행보다 아래로 떨어지면 사라진다 (보드 아래 글자를 덮지 않게). */
        float floor = Float.MAX_VALUE;

        Particle floor(float row) {
            floor = row;
            return this;
        }

        Particle(float x, float y, float vx, float vy, float size, Color color, float life, float age, float gravity) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.size = size;
            this.color = color;
            this.life = life;
            this.age = age;
            this.gravity = gravity;
        }
    }

    private static final class Popup {
        final String text;
        final float x;
        final float y;
        final float height;
        final float maxWidth;
        final Color color;
        final boolean rainbow;
        long ageNanos;

        Popup(String text, float x, float y, float height, float maxWidth, Color color, boolean rainbow,
              long ageNanos) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.height = height;
            this.maxWidth = maxWidth;
            this.color = color;
            this.rainbow = rainbow;
            this.ageNanos = ageNanos;
        }
    }

    private static final class Flash {
        final float x;
        final float y;
        final float width;
        final float height;
        final float thickness;
        final Color color;
        final float alpha;
        final long lifeNanos;
        long ageNanos;

        Flash(float x, float y, float width, float height, float thickness, Color color, float alpha, long ageNanos) {
            this(x, y, width, height, thickness, color, alpha, ageNanos, FLASH_NANOS);
        }

        Flash(float x, float y, float width, float height, float thickness, Color color, float alpha, long ageNanos,
              long lifeNanos) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.thickness = thickness;
            this.color = color;
            this.alpha = alpha;
            this.ageNanos = ageNanos;
            this.lifeNanos = lifeNanos;
        }
    }

    private static final class Ring {
        final float x;
        final float y;
        final Color color;
        long ageNanos;

        Ring(float x, float y, Color color, long ageNanos) {
            this.x = x;
            this.y = y;
            this.color = color;
            this.ageNanos = ageNanos;
        }
    }

    /** 공격 구슬: 출발점에서 도착점까지 위로 휘어 날아간다. */
    private static final class Projectile {
        final float fromX;
        final float fromY;
        final float toX;
        final float toY;
        long ageNanos;

        Projectile(float fromX, float fromY, float toX, float toY, long ageNanos) {
            this.fromX = fromX;
            this.fromY = fromY;
            this.toX = toX;
            this.toY = toY;
            this.ageNanos = ageNanos;
        }

        float[] position() {
            float p = Math.min(1f, ageNanos / (float) PROJECTILE_NANOS);
            float eased = 1 - (1 - p) * (1 - p);
            float x = fromX + (toX - fromX) * eased;
            float arc = -6f * 4 * p * (1 - p);
            float y = fromY + (toY - fromY) * eased + arc;
            return new float[] {x, y};
        }
    }
}
