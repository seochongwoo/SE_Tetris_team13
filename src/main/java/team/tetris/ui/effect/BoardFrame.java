package team.tetris.ui.effect;

import java.awt.Color;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * 효과를 고르기 위해 화면이 프레임마다 건네는 보드 하나의 요약. {@link Effects}는 직전 프레임의 요약과 비교해
 * 줄 삭제·공격·패배 같은 일을 알아낸다. 1인 게임, 로컬 대전, P2P(상대 보드 포함)가 모두 같은 요약을 쓴다.
 *
 * @param clearedLines     지금까지 지운 줄 수
 * @param pending          받을 줄 대기열의 줄 수 (받을 줄이 없는 모드는 0)
 * @param stackHeight      쌓인 블록의 높이 (바닥이 0)
 * @param outcome          진행 중인지, 이겼는지, 졌는지
 * @param animationElapsed 줄 삭제 연출이 시작된 뒤 흐른 시간. 연출 중이 아니면 -1
 * @param removed          이번 줄 삭제 연출에서 사라지는 칸 (줄 삭제와 아이템이 지운 칸). 알 수 없으면 빈 목록
 * @param rowsCleared      이번 연출에서 줄 단위로 지운 줄의 행 번호 (아이템이 지운 칸과 구분하는 데 쓴다)
 * @param cells            지금 보드에 놓인 칸. 패배 연출에서만 부르므로 필요할 때 계산한다
 */
public record BoardFrame(int clearedLines, int pending, int stackHeight, Outcome outcome, long animationElapsed,
                         List<Burst> removed, List<Integer> rowsCleared, Supplier<List<Burst>> cells) {

    /** 보드 한 판의 상태. */
    public enum Outcome { PLAYING, WON, LOST, DRAW }

    /** 효과를 낼 보드 칸 하나와 그 색. */
    public record Burst(int x, int y, Color color) {
        public Burst {
            Objects.requireNonNull(color, "color");
        }
    }

    public BoardFrame {
        Objects.requireNonNull(outcome, "outcome");
        removed = List.copyOf(removed);
        rowsCleared = List.copyOf(rowsCleared);
        Objects.requireNonNull(cells, "cells");
    }

    /** 연출 정보 없이 숫자만 아는 보드 (P2P 상대 보드처럼). */
    public static BoardFrame summary(int clearedLines, int pending, int stackHeight, Outcome outcome,
                                     Supplier<List<Burst>> cells) {
        return new BoardFrame(clearedLines, pending, stackHeight, outcome, -1, List.of(), List.of(), cells);
    }
}
