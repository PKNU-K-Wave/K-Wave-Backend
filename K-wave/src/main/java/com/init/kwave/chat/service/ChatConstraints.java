package com.init.kwave.chat.service;

import java.util.*;
import java.util.regex.*;

/** Structured exclusions are applied to retrieval, never delegated to generated prose. */
public record ChatConstraints(String normalized, List<String> excludedMoods, Integer year,
                              boolean lowerIntensity, String groupGender) {
    public static ChatConstraints parse(String message) {
        String value = message;
        List<String> moods = new ArrayList<>();
        for (String[] mood : List.of(new String[]{"sad", "sad|슬픈|슬프|悲しい|忧伤|憂傷"},
                new String[]{"intense", "intense|강렬한|激しい|强烈|強烈"},
                new String[]{"romantic", "romantic|로맨틱|ロマンチック|浪漫"},
                new String[]{"happy", "happy|cheerful|신나는|明るい|欢快|歡快"},
                new String[]{"calm", "calm|relaxing|잔잔한|穏やか|平静|平靜"})) {
            if(mood[0].equals("romantic")&&CatalogIntent.has(message,"movies?|films?|dramas?|영화|드라마|映画|ドラマ|电影|电视剧"))continue;
            Pattern negative = Pattern.compile("(?i)(?<![a-z])(?:not(?: too)?|no|without|avoid|less|anything but|don't want|do not want)\\s+(?:" + mood[1]
                    + ")(?![a-z])|(?:不要|不想要|不太)(?:" + mood[1] + ")|(?:" + mood[1] + ")(?:\\s*(?:말고|빼고|제외)|以外|じゃない|ではない|ない)");
            if (negative.matcher(value).find()) { moods.add(mood[0]); value = negative.matcher(value).replaceAll(" "); }
        }
        Pattern lessScary = Pattern.compile("(?i)(?:less|not too|not so)\\s+(?:scary|frightening|violent)|덜\\s*(?:무서운|무섭|잔인한)|많이\\s*무섭지\\s*않은|怖すぎない|あまり怖くない|不太恐怖|不那么恐怖|不那麼恐怖");
        boolean lower = lessScary.matcher(value).find();
        value = lessScary.matcher(value).replaceAll(" without horror without thriller ");
        Matcher year = Pattern.compile("(?i)\\b(?:in|from|during|year)\\s+((?:19|20)\\d{2})(?!\\d)|((?:19|20)\\d{2})(?:年|년)").matcher(value);
        Integer selectedYear = null;
        if(year.find()){
            selectedYear=Integer.valueOf(year.group(1)!=null?year.group(1):year.group(2));
            value=year.replaceFirst(" ");
        } else if(CatalogIntent.has(message,"recommend|suggest|추천|おすすめ|推荐|推薦")) {
            Matcher prefix=Pattern.compile("\\b((?:19|20)\\d{2})\\s+(?=(?:Korean\\s+)?(?:movies?|films?|dramas?|songs?|artists?|groups?))",Pattern.CASE_INSENSITIVE).matcher(value);
            if(prefix.find()){selectedYear=Integer.valueOf(prefix.group(1));value=prefix.replaceFirst(" ");}
        }
        String gender = CatalogIntent.has(message, "girl groups?|female|걸그룹|여자 그룹|ガールズグループ|女团|女團") ? "female"
                : CatalogIntent.has(message, "boy groups?|male|보이그룹|남자 그룹|ボーイズグループ|男团|男團") ? "male" : null;
        return new ChatConstraints(value, List.copyOf(moods), selectedYear, lower, gender);
    }
}
