package team.tetris.ui.screen;

import java.awt.Color;
import java.util.List;
import java.util.Map;
import team.tetris.ui.render.PixelArt;

/**
 * 「대성당 수호자 도전」 수호자 다섯의 16×16 도트 초상화. 팀이 직접 찍은 그림이며 외부 이미지를 쓰지 않는다.
 * 순서는 {@link team.tetris.application.battle.GuardianStage#ALL}과 같다.
 */
final class GuardianPortraits {

    private static final Color OUTLINE = new Color(22, 18, 30);

    private GuardianPortraits() {
    }

    /** 견습 수도사: 갈색 두건과 허리끈. */
    static final PixelArt MONK = new PixelArt(List.of(
            "................",
            "......KKKK......",
            "....KKbbbbKK....",
            "...KbbbbbbbbK...",
            "..KbbbdddddbbK..",
            "..KbbdssssdbbK..",
            "..KbbdessedbbK..",
            "..KbbdssssdbbK..",
            "..KbbbdssdbbbK..",
            ".KbbbbbddbbbbbK.",
            ".KbbbbbbbbbbbbK.",
            ".KbbsbyyyybsbbK.",
            ".KbbbbbyybbbbbK.",
            ".KbbbbbybbbbbbK.",
            "KbbbbbbbbbbbbbbK",
            "KKKKKKKKKKKKKKKK"),
            Map.of('K', OUTLINE, 'b', new Color(128, 86, 52), 'd', new Color(84, 54, 34),
                    's', new Color(240, 200, 160), 'e', new Color(40, 30, 40), 'y', new Color(222, 190, 92)));

    /** 종지기: 종탑의 청동 종. */
    static final PixelArt BELL = new PixelArt(List.of(
            "................",
            ".......KK.......",
            "......KyyK......",
            ".....KKyyKK.....",
            "....KyyyyyyK....",
            "...KyyywyyyyK...",
            "...KyywyyyyyK...",
            "...KyywyyyyyK...",
            "...KyyyyyyyyK...",
            "..KyyyyyyyyyyK..",
            "..KyyyyyyyyyyK..",
            ".KooooooooooooK.",
            ".KKKKKKKKKKKKKK.",
            "......KyyK......",
            ".......KK.......",
            "................"),
            Map.of('K', OUTLINE, 'y', new Color(214, 164, 64), 'o', new Color(150, 104, 38),
                    'w', new Color(255, 240, 180)));

    /** 유리공: 색유리를 이어 붙인 장미창. */
    static final PixelArt ROSE_WINDOW = new PixelArt(List.of(
            "......KKKK......",
            "....KKrrbbKK....",
            "...KrrrKKbbbK...",
            "..KrrrKyyKbbbK..",
            ".KgggKyyyyKpppK.",
            ".KgggKyyyyKpppK.",
            "KKKKKKyyyyKKKKKK",
            "KcccKKyyyyKKrrrK",
            "KcccKKyyyyKKrrrK",
            "KKKKKKyyyyKKKKKK",
            ".KbbbKyyyyKgggK.",
            ".KbbbKyyyyKgggK.",
            "..KbbbKyyKcccK..",
            "...KbbbKKcccK...",
            "....KKppppKK....",
            "......KKKK......"),
            Map.of('K', OUTLINE, 'r', new Color(225, 70, 80), 'b', new Color(80, 130, 240),
                    'g', new Color(80, 200, 110), 'p', new Color(170, 90, 220), 'c', new Color(80, 210, 230),
                    'y', new Color(255, 215, 90)));

    /** 성기사: 붉은 십자가 그려진 투구와 푸른 겉옷. */
    static final PixelArt PALADIN = new PixelArt(List.of(
            "................",
            ".....KKKKKK.....",
            "....KwwwwwwK....",
            "...KwwwwwwwwK...",
            "...KwwwrrwwwK...",
            "...KwwrrrrwwK...",
            "...KwwwrrwwwK...",
            "...KwwwrrwwwK...",
            "...KKKKKKKKKK...",
            "...KgKKggKKgK...",
            "...KwwwwwwwwK...",
            "...KwwwwwwwwK...",
            "....KwwwwwwK....",
            "..KKKggggggKKK..",
            ".KbbbbbbbbbbbbK.",
            "KbbbbbbbbbbbbbbK"),
            Map.of('K', OUTLINE, 'w', new Color(205, 210, 225), 'r', new Color(210, 50, 60),
                    'g', new Color(220, 180, 70), 'b', new Color(60, 90, 190)));

    /** 대성당의 수호자: 금빛 후광, 빛나는 눈, 날개 달린 석상. */
    static final PixelArt GUARDIAN = new PixelArt(List.of(
            "................",
            ".....KyyyyK.....",
            "......KKKK......",
            ".....KggggK.....",
            "....KgeggegK....",
            "....KggggggK....",
            ".K...KggggK...K.",
            "KwK.KppppppK.KwK",
            "KwwKKppppppKKwwK",
            "KwwwKppyyppKwwwK",
            "KwwwKppyyppKwwwK",
            ".KwwKppppppKwwK.",
            "..KwKppppppKwK..",
            "...KppppppppK...",
            "..KppppppppppK..",
            "..KKKKKKKKKKKK.."),
            Map.of('K', OUTLINE, 'y', new Color(255, 215, 90), 'g', new Color(172, 172, 188),
                    'e', new Color(120, 255, 255), 'p', new Color(128, 60, 160), 'w', new Color(232, 232, 246)));

    /** 단계 번호(1부터)의 초상화. 수호자가 다섯보다 많으면 앞에서부터 다시 쓴다. */
    static PixelArt of(int number) {
        List<PixelArt> all = List.of(MONK, BELL, ROSE_WINDOW, PALADIN, GUARDIAN);
        return all.get((number - 1) % all.size());
    }
}
