package team.tetris.application.battle;

import java.util.List;
import java.util.Objects;

/**
 * 「대성당 수호자 도전」 한 번의 진행 상황: 지금 몇 번째 수호자인지, 지금까지 든 시간과 도전 횟수. 지면 같은
 * 단계를 다시 하고, 이기면 다음 단계로 간다. 마지막 단계를 이기면 클리어다.
 */
public final class GuardianRun {

    private final List<GuardianStage> stages;
    private int index;
    private boolean cleared;
    private long playNanos;
    private int attempts;

    public GuardianRun() {
        this(GuardianStage.ALL);
    }

    public GuardianRun(List<GuardianStage> stages) {
        this.stages = List.copyOf(Objects.requireNonNull(stages, "stages"));
        if (this.stages.isEmpty()) {
            throw new IllegalArgumentException("A run needs at least one stage");
        }
    }

    public List<GuardianStage> stages() {
        return stages;
    }

    /** 지금 도전할 수호자. 클리어한 뒤에는 마지막 수호자. */
    public GuardianStage stage() {
        return stages.get(index);
    }

    /** 이긴 수호자 수. */
    public int defeated() {
        return cleared ? stages.size() : index;
    }

    public boolean cleared() {
        return cleared;
    }

    public boolean lastStage() {
        return index == stages.size() - 1;
    }

    /** 대전을 실제로 진행한 시간 (카운트다운·정지·결과 화면 제외). */
    public long playNanos() {
        return playNanos;
    }

    /** 지금까지 시작한 대전 수 (다시 도전 포함). */
    public int attempts() {
        return attempts;
    }

    /** 이 단계의 대전을 시작한다. */
    public void start() {
        if (cleared) {
            throw new IllegalStateException("The run is already cleared");
        }
        attempts++;
    }

    public void addPlayTime(long nanos) {
        if (nanos < 0) {
            throw new IllegalArgumentException("Play time must be non-negative");
        }
        playNanos += nanos;
    }

    /** 지금 수호자를 이겼다. 마지막 수호자였으면 클리어. */
    public void win() {
        if (cleared) {
            throw new IllegalStateException("The run is already cleared");
        }
        if (lastStage()) {
            cleared = true;
        } else {
            index++;
        }
    }
}
