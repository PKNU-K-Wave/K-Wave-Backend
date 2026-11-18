package com.init.kwave.chat.service;

import com.init.kwave.chat.dto.ChatTurnRequest;
import java.util.List;
import java.util.regex.Pattern;

public final class ChatQueryPolicy {
    private static final Pattern WEB_QUERY = Pattern.compile(
            "\\b(places?|locations?|filming|where|address|latest|recent|currently|today|opening hours|tickets?|prices?)\\b"
            + "|촬영지|촬영 장소|어디|주소|최근|최신|영업시간|로케이션"
            + "|ロケ地|撮影場所|場所|住所|最新|最近|営業時間"
            + "|拍摄地|拍攝地|取景地|地点|地點|地址|最新|最近|营业时间", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private ChatQueryPolicy() {}

    public static boolean requiresWeb(String message, List<ChatTurnRequest> history) {
        if (WEB_QUERY.matcher(message).find()) return true;
        if (CatalogIntent.has(message,"recommend|suggest|cast|director|members|genre|plot|summary|추천|출연|감독|줄거리|おすすめ|出演|監督|あらすじ|推荐|演员|导演|剧情")) return false;
        // A short follow-up can refer to a location or current fact from the previous user turn.
        if (!Pattern.compile("\\b(more|there|that|it|yes)\\b|더 알려|そこ|詳しく|更多|那里", Pattern.CASE_INSENSITIVE).matcher(message).find()) return false;
        for (int i = history.size() - 1; i >= 0; i--) {
            ChatTurnRequest turn = history.get(i);
            if ("user".equals(turn.role())) return WEB_QUERY.matcher(turn.content()).find();
        }
        return false;
    }

    public static String unavailable(String language) {
        return switch (language) {
            case "zh" -> "目前无法核实这项地点或最新信息，因此不能可靠地提供答案。请稍后重试。";
            case "ja" -> "現在、この場所や最新情報を確認できないため、確かな回答をお伝えできません。後でもう一度お試しください。";
            default -> "I couldn't verify this location or current information right now, so I can't give a reliable answer. Please try again later.";
        };
    }
}
