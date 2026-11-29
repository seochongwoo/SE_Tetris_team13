package team.tetris.application.battle;

import java.util.List;
import java.util.Objects;
import team.tetris.application.model.GameMode;

/**
 * 「대성당 수호자 도전」의 한 단계: 혼자서 컴퓨터 수호자 다섯을 차례로 이기는 승급전이다. 단계마다 컴퓨터의
 * 실력(키 간격·실수·NEXT 읽기)과 대전 모드가 다르고, 마지막 수호자는 특수 능력을 쓴다.
 *
 * <p>컴퓨터가 키를 누르는 간격은 도전 과제 CH-1의 0.5~1초 안에서 정한다.
 *
 * @param number        1부터 시작하는 단계 번호
 * @param name          수호자 이름
 * @param shortName     보드 옆 정보 칸에 쓰는 짧은 이름 (한글 3자 이내)
 * @param description   소개 한 줄 (소개 화면 폭에 맞게 38칸 이내)
 * @param mode          대전 모드 (일반·아이템)
 * @param intervalNanos 컴퓨터가 키를 누르는 간격
 * @param mistakeRate   블록마다 차선 자리에 놓을 확률
 * @param mistakeRank   실수할 때 고르는 자리: 2등부터 이 등수까지
 * @param lookAhead     NEXT 블록까지 보는지
 * @param skillNanos    특수 능력(심판의 종: 상대에게 공격 줄 1줄)을 쓰는 간격. 없으면 0
 */
public record GuardianStage(int number, String name, String shortName, String description, GameMode mode, long intervalNanos,
                            double mistakeRate, int mistakeRank, boolean lookAhead, long skillNanos) {

    /** 다섯 수호자. 뒤로 갈수록 빠르고 정확하며, 마지막 수호자는 심판의 종을 울린다. */
    public static final List<GuardianStage> ALL = List.of(
            new GuardianStage(1, "견습 수도사", "수도사", "문을 지키는 견습생. 아직 손이 서툴다.",
                    GameMode.NORMAL, 1_000_000_000L, 0.45, 5, false, 0),
            new GuardianStage(2, "종지기", "종지기", "종탑의 종지기. 손은 빠르지만 덤벙댄다.",
                    GameMode.NORMAL, 750_000_000L, 0.3, 4, false, 0),
            new GuardianStage(3, "유리공", "유리공", "유리창 장인. 아이템을 다룰 줄 안다.",
                    GameMode.ITEM, 750_000_000L, 0.15, 3, false, 0),
            new GuardianStage(4, "성기사", "성기사", "흔들림 없는 기사. 다음 블록을 읽는다.",
                    GameMode.NORMAL, 600_000_000L, 0, 1, true, 0),
            new GuardianStage(5, "대성당의 수호자", "수호자", "마지막 관문. 30초마다 종을 울린다.",
                    GameMode.ITEM, 500_000_000L, 0, 1, true, 30_000_000_000L));

    public GuardianStage {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(shortName, "shortName");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(mode, "mode");
        if (number < 1 || intervalNanos < 500_000_000L || intervalNanos > 1_000_000_000L || skillNanos < 0) {
            throw new IllegalArgumentException("Invalid guardian stage " + number);
        }
    }

    /** 이 단계의 컴퓨터. */
    public ComputerPlayer computer() {
        return new ComputerPlayer(lookAhead, mistakeRate, mistakeRank);
    }

    /** 소개 화면에 보여 줄 특징 목록. */
    public List<String> traits() {
        String speed = java.math.BigDecimal.valueOf(intervalNanos, 9).stripTrailingZeros().toPlainString() + "초마다 입력";
        String mistakes = mistakeRate == 0 ? "실수 없음" : mistakeRate >= 0.3 ? "자주 실수" : "가끔 실수";
        String next = lookAhead ? "NEXT까지 읽음" : "지금 블록만 봄";
        String modeName = mode == GameMode.ITEM ? "아이템 대전" : "일반 대전";
        return skillNanos > 0
                ? List.of(speed, mistakes, next, modeName, "심판의 종: " + skillNanos / 1_000_000_000L + "초마다 공격 1줄")
                : List.of(speed, mistakes, next, modeName);
    }
}
