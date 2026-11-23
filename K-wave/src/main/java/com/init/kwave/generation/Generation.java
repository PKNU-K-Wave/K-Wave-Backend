package com.init.kwave.generation;

import com.init.kwave.common.util.SupportedLanguage;

import java.util.Arrays;
import java.util.Map;

// K-pop 세대 구분과 소개 문구. code 는 artist.generation 에 저장된 값과 같다
// 기간은 아티스트 CSV 의 세대별 데뷔연도(1세대 1996~2003 … 5세대 2023~)와 겹치지 않게 맞췄다
public enum Generation {

    FIRST("1세대", 1996, 2003, Map.of(
            "ko", "H.O.T, S.E.S, 신화, 핑클 등 기획사가 훈련시킨 아이돌 그룹이 처음 등장한 시기. 팬클럽과 응원 문화가 자리 잡았고, BoA 등이 일본 진출의 길을 열었다.",
            "en", "The era when agency-trained idol groups first appeared, led by H.O.T., S.E.S., Shinhwa and Fin.K.L. Organized fan clubs and cheering culture took shape, and acts like BoA paved the way into Japan.",
            "ja", "H.O.T.、S.E.S.、SHINHWA、Fin.K.Lなど、事務所が育成したアイドルグループが初めて登場した時代。ファンクラブや応援文化が定着し、BoAなどが日本進出の道を開いた。",
            "zh", "H.O.T.、S.E.S.、神话、Fin.K.L等由经纪公司培养的偶像团体首次登场的时期。粉丝俱乐部与应援文化逐渐形成，BoA等歌手开辟了进军日本的道路。")),

    SECOND("2세대", 2004, 2011, Map.of(
            "ko", "슈퍼주니어, 빅뱅, 소녀시대, 원더걸스 등이 한류를 아시아 전역으로 넓힌 시기. 중독성 있는 후크송과 일본·동남아 진출이 활발했고, 유튜브로 해외 팬이 늘기 시작했다.",
            "en", "Super Junior, BIGBANG, Girls' Generation and Wonder Girls carried the Korean Wave across Asia. Catchy hook songs and tours in Japan and Southeast Asia defined the era, and YouTube began bringing in overseas fans.",
            "ja", "SUPER JUNIOR、BIGBANG、少女時代、Wonder Girlsが韓流をアジア全域に広げた時代。中毒性のあるフックソングや日本・東南アジア進出が活発になり、YouTubeを通じて海外ファンが増え始めた。",
            "zh", "Super Junior、BIGBANG、少女时代、Wonder Girls将韩流推向整个亚洲的时期。洗脑的副歌歌曲与进军日本、东南亚十分活跃，海外粉丝也开始通过YouTube增加。")),

    THIRD("3세대", 2012, 2017, Map.of(
            "ko", "EXO, BTS, TWICE, BLACKPINK 등이 SNS와 유튜브를 발판으로 미국·유럽까지 팬덤을 넓힌 시기. 자체 콘텐츠와 팬 소통이 중요해졌고, K-pop이 세계 차트에 오르기 시작했다.",
            "en", "EXO, BTS, TWICE and BLACKPINK used social media and YouTube to grow fandoms as far as the US and Europe. Self-produced content and direct fan communication became central, and K-pop began entering global charts.",
            "ja", "EXO、BTS、TWICE、BLACKPINKなどがSNSとYouTubeを足がかりに、アメリカやヨーロッパまでファンダムを広げた時代。自主コンテンツやファンとの交流が重要になり、K-POPが世界のチャートに入り始めた。",
            "zh", "EXO、BTS、TWICE、BLACKPINK等以社交媒体和YouTube为跳板，将粉丝群扩展到美国和欧洲的时期。自制内容与粉丝互动变得重要，K-pop开始登上全球榜单。")),

    FOURTH("4세대", 2018, 2022, Map.of(
            "ko", "Stray Kids, ITZY, aespa, IVE 등 데뷔 때부터 해외 시장을 겨냥한 그룹이 많아진 시기. 코로나로 온라인 콘서트와 팬 플랫폼이 자리 잡았고, 세계관과 콘셉트가 강해졌다.",
            "en", "Groups such as Stray Kids, ITZY, aespa and IVE targeted global audiences from debut. The pandemic made online concerts and fan platforms standard, and storyline-driven concepts grew stronger.",
            "ja", "Stray Kids、ITZY、aespa、IVEなど、デビュー時から海外市場を狙うグループが増えた時代。コロナ禍でオンラインコンサートやファンプラットフォームが定着し、世界観やコンセプトがより強くなった。",
            "zh", "Stray Kids、ITZY、aespa、IVE等从出道起就瞄准海外市场的团体增多的时期。疫情让线上演唱会和粉丝平台成为常态，世界观与概念也变得更加鲜明。")),

    FIFTH("5세대", 2023, null, Map.of(
            "ko", "RIIZE, ZEROBASEONE, BABYMONSTER, ILLIT 등 2023년 이후 데뷔한 세대. 숏폼 챌린지로 곡이 퍼지고, 버추얼 아이돌(PLAVE)처럼 새로운 형태의 그룹도 등장했다.",
            "en", "Acts debuting from 2023 on, including RIIZE, ZEROBASEONE, BABYMONSTER and ILLIT. Songs spread through short-form challenges, and new formats such as virtual idols (PLAVE) have appeared.",
            "ja", "RIIZE、ZEROBASEONE、BABYMONSTER、ILLITなど2023年以降にデビューした世代。ショート動画のチャレンジで曲が広まり、バーチャルアイドル(PLAVE)のような新しい形のグループも登場した。",
            "zh", "RIIZE、ZEROBASEONE、BABYMONSTER、ILLIT等2023年以后出道的一代。歌曲通过短视频挑战传播，也出现了虚拟偶像（PLAVE）等新形态的团体。"));

    private static final String[] ORDINAL_SUFFIXES = {"st", "nd", "rd", "th", "th"};
    private static final String[] CHINESE_NUMBERS = {"一", "二", "三", "四", "五"};

    private final String code;
    private final int startYear;
    // 현재 진행 중인 세대는 null
    private final Integer endYear;
    private final Map<String, String> descriptions;

    Generation(String code, int startYear, Integer endYear, Map<String, String> descriptions) {
        this.code = code;
        this.startYear = startYear;
        this.endYear = endYear;
        this.descriptions = descriptions;
    }

    public String code() {
        return code;
    }

    public int startYear() {
        return startYear;
    }

    public Integer endYear() {
        return endYear;
    }

    // 예: 2004~2011, 진행 중이면 2023~
    public String period() {
        return startYear + "~" + (endYear == null ? "" : endYear);
    }

    // 화면에 보여 줄 세대 이름. ko 는 저장값 그대로(4세대), en 4th Gen, ja 第4世代, zh 第四代
    public String displayName(String language) {
        int number = ordinal() + 1;
        return switch (language == null ? "" : language) {
            case "en" -> number + ORDINAL_SUFFIXES[number - 1] + " Gen";
            case "ja" -> "第" + number + "世代";
            case "zh" -> "第" + CHINESE_NUMBERS[number - 1] + "代";
            default -> code;
        };
    }

    // artist.generation 저장값(1세대 등)의 요청 언어 이름. 비었거나 모르는 값이면 저장값 그대로
    public static String displayName(String code, String language) {
        if (code == null) {
            return null;
        }
        return Arrays.stream(values())
                .filter(generation -> generation.code.equals(code))
                .findFirst()
                .map(generation -> generation.displayName(language))
                .orElse(code);
    }

    // 4개 언어가 모두 있으므로 지원 언어면 항상 찾는다. 혹시 없으면 한국어
    public String description(String language) {
        return descriptions.getOrDefault(language, descriptions.get(SupportedLanguage.KOREAN));
    }
}
