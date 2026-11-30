package com.init.kwave.chat.service;

import java.util.*;
import java.util.regex.*;

/** Bounded, multilingual catalog intent rules. No network calls or generated facts. */
public record CatalogIntent(Kind kind, String domain, String videoType, List<String> genres,
                            List<String> excludedGenres, String songGenre, String mood,
                            String generation, boolean similar, boolean deictic, boolean withOst, boolean groupsOnly, boolean soloOnly, String query,
                            List<String> excludedMoods, Integer year, boolean lowerIntensity, String groupGender) {
    public enum Kind { GREETING, THANKS, HELP, RECOMMEND, CAST, DIRECTOR, OST, MEMBERS, SONGS,
        ARTIST, RELEASE, GENRE, AGENCY, GENERATION, EPISODES, RATING, SUMMARY, DETAILS, UNSUPPORTED, AVAILABILITY }
    private static final Map<String,String> GENRES = new LinkedHashMap<>();
    static {
        GENRES.put("ROMANCE", "romances?|romantic|로맨스|멜로|恋愛|ラブロマンス|爱情|愛情|浪漫");
        GENRES.put("COMEDY", "comedy|comedies|funny|코미디|コメディ|喜剧|喜劇");
        GENRES.put("HORROR", "horrors?|scary|공포|ホラー|恐怖");
        GENRES.put("THRILLER", "thrillers?|suspense|스릴러|スリラー|惊悚|驚悚");
        GENRES.put("ACTION", "action|액션|アクション|动作|動作");
        GENRES.put("CRIME", "crime|범죄|犯罪");
        GENRES.put("MYSTERY", "mystery|mysteries|미스터리|ミステリー|悬疑|懸疑");
        GENRES.put("FANTASY", "fantasy|판타지|ファンタジー|奇幻");
        GENRES.put("SF", "sci[- ]?fi|science fiction|sf|공상과학|科幻");
        GENRES.put("ADVENTURE", "adventure|모험|アドベンチャー|冒险|冒險");
        GENRES.put("HISTORY", "historical|history|사극|역사|時代劇|历史|歷史");
        GENRES.put("ANIMATION", "animation|animated|애니메이션|アニメ|动画|動畫");
        GENRES.put("FAMILY", "family|가족|ファミリー|家庭");
    }
    public static CatalogIntent parse(String raw) {
        ChatConstraints constraints = ChatConstraints.parse(raw);
        raw = constraints.normalized();
        String s=raw.strip().toLowerCase(Locale.ROOT);
        String domain=null, type=null;
        if (has(s,"watch|watching|볼만한|볼 만한|何を見|看什么|看什麼")) domain="video";
        if (has(s,"listen|listening|들을만한|何を聴|听什么|聽什麼")) domain="song";
        if (has(s,"movies?|films?|영화|映画|电影|電影")) {domain="video";type="MOVIE";}
        if (has(s,"dramas?|series|드라마|ドラマ|电视剧|電視劇|韩剧|韓劇")) {type="MOVIE".equals(type)?null:"DRAMA";domain="video";}
        if (has(s,"videos?|영상|ビデオ|视频|視頻")) {domain="video";type=null;}
        if (has(s,"songs?|tracks?|music|k[- ]?pop|soundtracks?|ost|노래|음악|楽曲|音楽|歌曲|音乐|音樂|曲|歌(?!手)")) domain="song";
        if (has(s,"artists?|idols?|groups?|bands?|아티스트|아이돌|그룹|가수|アーティスト|アイドル|グループ|歌手|组合|組合|艺人|藝人")) domain="idol";
        List<String> tags=new ArrayList<>(), excluded=new ArrayList<>();
        GENRES.forEach((code,aliases)->{
            if(has(s,aliases)) {
                String negative="(?:\\b(?:do not|don't|dont|not|no|without|avoid|except|dislike|hate)\\s+(?:(?:like|want|any|into|more)\\s+)?(?:"+aliases+")\\b)|(?:(?:不要|不想要|别推荐)(?:"+aliases+"))|(?:(?:"+aliases+")(?:\\s*(?:빼고|제외|말고|싫어)|以外|なし))";
                if(Pattern.compile(negative,Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE).matcher(s).find()) excluded.add(code);else tags.add(code);
            }
        });
        boolean similar=has(s,"similar|like this|like that|like it|(?:songs?|tracks?|music|movies?|films?|dramas?|shows?|series|videos?|groups?|artists?|idols?) like|same (?:genre|mood|agency)|비슷|유사|같은|似て|似た|类似|類似|相似");
        boolean deictic=similar||has(s,"this|that|it|its|they|them|their|these|those|tell me more|more about|이거|이 작품|그 작품|이 영화|이 드라마|이 노래|더 알려|この|その|これ|それ|もっと|詳しく|这个|這個|这部|這部|它|更多");
        Kind kind=Kind.DETAILS;
        if(has(s,"recommend(?:ation)?s?|suggest|what (?:should|can|could) i (?:watch|listen)|what to watch|looking for|i(?:'d| would) like|i feel like|i want (?!to know|to learn)|추천|おすすめ|勧め|推荐|推薦")||similar)kind=Kind.RECOMMEND;
        else if(has(s,"cast|actors?|actresses|who (?:stars|plays)|who(?:'s| is| are) in|starring|acted in|acting in|누가 나와|누가 나오|나오는 사람|출연|배우|出演|俳優|キャスト|演员|演員"))kind=Kind.CAST;
        else if(has(s,"director|directed|감독|監督|导演|導演"))kind=Kind.DIRECTOR;
        else if(has(s,"ost|soundtracks?|오에스티|사운드트랙|サウンドトラック|原声|原聲"))kind=Kind.OST;
        else if(has(s,"members?|멤버|メンバー|成员|成員"))kind=Kind.MEMBERS;
        else if(has(s,"episodes?|seasons?|몇 부작|몇 화|에피소드|何話|何シーズン|集数|集數|几集|幾集"))kind=Kind.EPISODES;
        else if(has(s,"agency|label|company|소속사|事務所|所属|经纪公司|經紀公司"))kind=Kind.AGENCY;
        else if(has(s,"generation|gen|세대|世代|第[1-9]代"))kind=Kind.GENERATION;
        else if(has(s,"sings?|sang|sung|singer|performed|부른|불렀|누가 불러|歌って|歌手是谁|谁唱|誰唱"))kind=Kind.ARTIST;
        else if(has(s,"released?|release date|when|debut|발매|개봉|데뷔|언제|公開|発売|デビュー|发行|發行|上映|出道"))kind=Kind.RELEASE;
        else if(has(s,"genre|mood|장르|분위기|ジャンル|ムード|类型|類型|曲风|曲風"))kind=Kind.GENRE;
        else if(has(s,"rating|rated|score|평점|评分|評分|評価"))kind=Kind.RATING;
        else if(has(s,"plot|story|summary|synopsis|about|줄거리|내용|あらすじ|ストーリー|剧情|劇情|讲什么|講什麼"))kind=Kind.SUMMARY;
        else if(has(s,"songs?|tracks?|노래|曲|歌曲"))kind=Kind.SONGS;
        if(has(s,"where.*(?:watch|stream)|streaming|netflix|ott|어디서.*(?:보|봐)|配信|どこで.*見|哪里.*看|哪裡.*看"))kind=Kind.AVAILABILITY;
        if(s.matches("(?:hi|hello|hey|안녕(?:하세요)?|こんにちは|你好|您好)[!.?\\s]*"))kind=Kind.GREETING;
        if(s.matches("(?:thanks?|thank you|고마워|감사합니다|ありがとう(?:ございます)?|谢谢|謝謝)[!.?\\s]*"))kind=Kind.THANKS;
        if(s.matches("(?:help|what can you do|도움말|뭘 할 수 있어|ヘルプ|何ができる|帮助|幫助)[!.?\\s]*"))kind=Kind.HELP;
        String songGenre=null;
        for(String[] g:List.of(new String[]{"Dance","dance|댄스|ダンス|舞曲"},new String[]{"Ballad","ballad|발라드|バラード|抒情"},new String[]{"Hip-Hop","hip[- ]?hop|rap|힙합|ヒップホップ|嘻哈"},new String[]{"Rock","rock|록|ロック|摇滚|搖滾"},new String[]{"R&B","r&b|rnb|알앤비"},new String[]{"Indie","indie|인디|インディー|独立|獨立"}))if(has(s,g[1]))songGenre=g[0];
        String mood=null;
        for(String[] g:List.of(new String[]{"happy","happy|cheerful|upbeat|신나는|밝은|明るい|欢快|歡快"},new String[]{"sad","sad|슬픈|切ない|悲しい|忧伤|憂傷"},new String[]{"calm","calm|relaxing|chill|잔잔|차분|穏やか|落ち着|平静|平靜"},new String[]{"romantic","romantic|로맨틱|ロマンチック|浪漫"},new String[]{"intense","intense|강렬|激しい|强烈|強烈"}))if(has(s,g[1]))mood=g[0];
        if(domain==null&&(songGenre!=null||mood!=null&&tags.isEmpty()))domain="song";
        if(domain==null&&!constraints.excludedMoods().isEmpty())domain="song";
        if(domain==null&&(!tags.isEmpty()||!excluded.isEmpty()))domain="video";
        if(mood!=null&&constraints.excludedMoods().contains(mood))mood=null;
        if("video".equals(domain)&&excluded.contains("ROMANCE")&&"romantic".equals(mood))mood=null;
        if(!constraints.excludedMoods().isEmpty()&&Set.of(Kind.DETAILS,Kind.SONGS).contains(kind))kind=Kind.RECOMMEND;
        if(kind==Kind.DETAILS&&domain!=null&&(!tags.isEmpty()||!excluded.isEmpty()||songGenre!=null||mood!=null||!constraints.excludedMoods().isEmpty()))kind=Kind.RECOMMEND;
        if(kind!=Kind.RECOMMEND&&has(s,"ending|budget|box office|why.*popular|결말|제작비|흥행 이유|結末|制作費|结局|結局|票房|制作预算"))kind=Kind.UNSUPPORTED;
        if(has(s,"ending|결말|結末|结局|結局")&&!has(s,"recommend|suggest|추천|おすすめ|推荐|推薦"))kind=Kind.UNSUPPORTED;
        Matcher gen=Pattern.compile("(?:([1-9])(?:st|nd|rd|th)?\\s*(?:gen(?:eration)?|세대)|第?([1-9])(?:世代|代))",Pattern.CASE_INSENSITIVE).matcher(s);
        String generation=gen.find()?Objects.toString(gen.group(1),gen.group(2))+"세대":null;
        if(generation!=null&&domain==null)domain="idol";
        boolean withOst=has(s,"ost|soundtracks?|사운드트랙|サウンドトラック|原声|原聲");
        if(kind==Kind.RECOMMEND&&withOst&&has(s,"dramas?|movies?|films?|videos?|드라마|영화|ドラマ|映画|电视剧|電影"))domain="video";
        String query=extractQuery(raw,kind,similar,deictic,tags,excluded,songGenre,mood);
        if(!constraints.excludedMoods().isEmpty()&&kind==Kind.RECOMMEND&&!similar)query="";
        if(kind==Kind.RECOMMEND&&generation!=null&&!similar)query="";
        boolean groupsOnly=has(s,"groups?|bands?|그룹|グループ|组合|組合");
        boolean soloOnly=has(s,"solo|솔로|ソロ|独唱|獨唱");
        // Browsing a category is not a title lookup (including the starter prompts).
        if(query.isBlank()&&!deictic&&domain!=null&&(kind==Kind.DETAILS||kind==Kind.SONGS))kind=Kind.RECOMMEND;
        return new CatalogIntent(kind,domain,type,List.copyOf(tags),List.copyOf(excluded),songGenre,mood,generation,similar,deictic,withOst,groupsOnly&&!soloOnly,soloOnly&&!groupsOnly,query,
                constraints.excludedMoods(), constraints.year(), constraints.lowerIntensity(), constraints.groupGender());
    }
    public static boolean has(String value,String aliases){
        // ASCII words use boundaries so 'it' never matches 'with' and 'hi' never matches a title.
        List<String> parts=new ArrayList<>();int depth=0,start=0;
        for(int i=0;i<aliases.length();i++){
            char c=aliases.charAt(i);
            if(c=='\\'){i++;continue;}
            if(c=='(')depth++;
            if(c==')')depth--;
            if(c=='|'&&depth==0){parts.add(aliases.substring(start,i));start=i+1;}
        }
        parts.add(aliases.substring(start));
        String pattern=parts.stream().map(part->part.chars().allMatch(c->c<128)?"(?<![A-Za-z0-9])(?:"+part+")(?![A-Za-z0-9])":"(?:"+part+")").collect(java.util.stream.Collectors.joining("|"));
        return Pattern.compile(pattern,Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE).matcher(value).find();
    }
    private static String extractQuery(String raw,Kind kind,boolean similar,boolean deictic,List<String> genres,List<String> excluded,String songGenre,String mood){
        if(raw.strip().matches("(?i)(?:what (?:should|can|could) i (?:watch|listen(?: to)?)(?: first| next| tonight| today)?|what to watch(?: first| next)?)[?! .]*"))return "";
        Matcher quoted=Pattern.compile("[\"“「『《]([^\"”」』》]{1,120})[\"”」』》]").matcher(raw);
        if(quoted.find())return quoted.group(1).strip();
        Matcher asian=Pattern.compile("^(.+?)(?:\\s*(?:와|과|이랑|랑|하고)?\\s*(?:비슷한|같은)|に似た)").matcher(raw);
        if(asian.find()&&!has(asian.group(1),"이거|이 작품|이 영화|この|これ"))return clean(asian.group(1));
        Matcher similarity=Pattern.compile("(?i)(?:similar to|like|类似于|類似於)\\s+(.+?)[?.!]*$").matcher(raw);
        if(similar&&similarity.find()&&!has(similarity.group(1),"this|that|it|this movie|this drama|これ|それ|这个|這個"))return clean(similarity.group(1).replaceAll("(?i)\\s+(?:but|without|not|except|that's|that is)\\b.*$",""));
        if(deictic&&(kind!=Kind.DETAILS||has(raw,"^(?:what|who|how|tell|can|could)|更多|もっと|더 알려")))return "";
        if(kind==Kind.RECOMMEND&&(deictic||!genres.isEmpty()||!excluded.isEmpty()||songGenre!=null||mood!=null))return "";
        String q=raw.replaceAll("(?i)^and\\s+","").replaceAll("(?i)^(?:please\\s+)?(?:(?:can|could|would) you\\s+)?(?:please\\s+)?(?:tell me(?: more)? about|tell me|show me|recommend(?: me)?|suggest(?: me)?|find(?: me)?|what is|what's|what about|who(?:'s| is| are) in|who stars in|who (?:sings|sang|sung|performs|performed)|who (?:are|is)|who directed|when was|give me|i want to know about)\\s+","");
        q=q.replaceAll("(?i)^(?:i(?:'m| am) looking for|looking for|i(?:'d| would) like(?: to watch| to listen to)?|i want(?: to watch| to listen to)?|i feel like)\\s+","");
        q=q.replaceAll("^(?:请|請)?(?:给我|給我)?(?:推荐|推薦)(?:一些|几部|幾部|几首|幾首|一部|一首|一个|一個)?","")
                .replaceAll("^おすすめの","").replaceAll("(?:を)?(?:おすすめして(?:ください)?|教えて(?:ください)?)$","")
                .replaceAll("\\s*(?:좀\\s*)?추천(?:해줘|해주세요|해 줘|해 주세요)?$","")
                .replaceAll("^\\s*(?:좀\\s*)?추천(?:해줘|해주세요|해 줘|해 주세요)\\s+","");
        q=q.replaceAll("(?i)\\b(?:cast|actors|director|members|soundtrack|ost|plot|story|summary|synopsis|release date|released|genre|mood|agency|generation)\\b","");
        q=q.replaceAll("(?i)(?<![a-z])(?:ost|soundtrack)(?![a-z])","");
        if(kind==Kind.SONGS||kind==Kind.RECOMMEND)q=q.replaceAll("(?i)\\b(?:songs|tracks)\\b","");
        q=q.replaceAll("(?i)^\\s*(?:what|who|when)\\s+(?:is|are|was|were)\\s+","");
        q=q.replaceAll("(?i)^\\s*(?:(?:of|for|about|in|the)\\s+)+","").replaceAll("(?i)\\s+(?:of|for|about|in|please|is|was)[?.!]*$","");
        q=q.replaceAll("(?i)\\s+(?:without|no)\\s+spoilers?[?.!]*$","");
        q=q.replaceAll("(?:の)?(?:監督|出演者|メンバー|あらすじ|所属事務所|ジャンル)(?:は誰|は|を教えて|について教えて)?|(?:的)?(?:导演|導演|演员|演員|成员|成員|剧情|劇情)(?:是谁|是誰|有哪些|是什么|是什麼)?|(?:감독|출연진|배우|멤버|줄거리|소속사|장르)(?:은|는|이|가)?(?:\\s*(?:누구야|누구|알려줘|알려주세요))?","");
        q=q.replaceAll("\\s*(?:좀\\s*)?알려\\s*(?:줘|주세요)$","");
        q=clean(q).replaceAll("\\s*(?:있어|있나요|있을까|있어요|없어|없을까)$","").replaceAll("^(?:有什么|有什麼|有没有|有沒有)","").replaceAll("(?:吗|嗎|呢)$","").replaceAll("^何か","").replaceAll("(?:ある|ありますか|あります)$","").replaceAll("(?:讲什么|講什麼|是什么|是什麼|是谁唱的|是誰唱的)$","").replaceAll("(?:的|の|は|が|を)+$","");
        q=clean(q);
        if(kind==Kind.EPISODES&&deictic)return "";
        if(q.matches("(?i)(?:the|of|for|about|in|a|an)"))return "";
        if(deictic&&q.matches("(?i)(?:more|details|더|もっと|詳しく|更多)"))return "";
        if(has(q,"^(?:this|that|it|this movie|this drama|this song|이거|이 작품|이 영화|이 드라마|これ|それ|この作品|这个|這個|这部电影|這部電影)$"))return "";
        if(q.matches("(?i)(?:(?:a|an|the|me|some|a few|any|good|great|best|top|korean|popular|k[- ]?pop|idol|solo)\\s+)*(?:k[- ]?)?(?:videos?|movies?|films?|dramas?|songs?|tracks?|music|artists?|groups?|bands?)(?:\\s+(?:to watch|to listen to|for me|for beginners))?"))return "";
        if(kind==Kind.RECOMMEND&&q.matches("(?i)k[- ]?pop"))return "";
        if(kind==Kind.RECOMMEND&&q.matches("(?i)(?:some )?solo artists?"))return "";
        if(q.matches("(?:(?:재밌는|재미있는|좋은|인기\\s*있는|인기|볼만한|신나는|슬픈|잔잔한|무서운|웃긴|감동적인|요즘|최신|한국)\\s*)*(?:영화|드라마|영상|노래|음악|아이돌|그룹)|(?:好看的|好听的|好聽的|热门的|熱門的)?(?:韩国|韓國)?(?:电影|電影|电视剧|電視劇|歌曲|歌|音乐|音樂|组合|組合)|(?:好看的|热门的|熱門的)?(?:韩剧|韓劇)|(?:面白い|人気の|おすすめの)?(?:韓国の?)?(?:映画|ドラマ|曲|音楽|グループ)(?:は|を|が)?"))return "";
        if(kind==Kind.RECOMMEND&&q.matches("(?i)(?:something|anything|some|a few|몇 개|아무거나|何か|一些)(?: (?:good|popular|for beginners|to start with|first))*"))return "";
        if(kind==Kind.RECOMMEND&&q.matches("(?i)(?:a |some )?(?:drama|movie|video|film)s? and (?:its|their)"))return "";
        return q.length()>120?q.substring(0,120):q;
    }
    private static String clean(String q){return q.replaceAll("[?？!！。]+$","").replaceAll("^[\\s:]+|[\\s:]+$","").replaceAll("\\s+"," ").strip();}
}


