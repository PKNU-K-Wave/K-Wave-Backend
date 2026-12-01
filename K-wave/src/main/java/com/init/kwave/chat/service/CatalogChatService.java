package com.init.kwave.chat.service;

import com.init.kwave.artist.dto.*;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.chat.dto.*;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.search.dto.SearchResultResponse;
import com.init.kwave.search.service.SearchService;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.service.SongService;
import com.init.kwave.video.dto.*;
import com.init.kwave.video.service.VideoService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.util.*;
import java.util.stream.Collectors;
import static com.init.kwave.chat.service.CatalogIntent.Kind;

/** Deterministic answers from public catalog DTOs. Never invents facts or scans entire tables. */
@Service
@RequiredArgsConstructor
public class CatalogChatService {
    private final SearchService search;
    private final VideoService videos;
    private final ArtistService artists;
    private final SongService songs;
    private static final int CANDIDATES=24;
    public record Decision(ChatResponse response, boolean complete, Map<String,Object> evidence) {}
    private record Subject(VideoResponse video, SongResponse song, ArtistResponse artist) {
        String title(){return video!=null?video.title():song!=null?song.title():artist.name();}
        String domain(){return video!=null?"video":song!=null?"song":"idol";}
        RecommendationResponse card(){return video!=null?cardOf(video):song!=null?cardOf(song):cardOf(artist);}
        Object facts(){return video!=null?video:song!=null?song:artist;}
    }

    public Decision answer(String message,String lang,ChatContextRequest context,List<ChatTurnRequest> history){
        CatalogIntent intent=CatalogIntent.parse(message);
        Optional<ChatResponse> policy = ChatAnswerPolicy.answer(message, lang);
        if (policy.isPresent()) return new Decision(policy.get(), true, Map.of());
        String help=tr(lang,"I can help with catalog movies, dramas, songs and artists. Ask for a plot, cast, director, OST, members, debut, or similar recommendations.","我可以查询目录中的电影、电视剧、歌曲和艺人。您可以问剧情、演员、导演、OST、成员、出道信息，或寻找相似作品。","登録された映画・ドラマ・曲・アーティストを案内できます。あらすじ、出演者、監督、OST、メンバー、デビュー、似た作品について質問してください。");
        if(intent.kind()==Kind.GREETING)return done(tr(lang,"Hi! ","您好！","こんにちは！")+help,List.of());
        if(intent.kind()==Kind.THANKS)return done(tr(lang,"You're welcome. What would you like to explore next?","不客气，接下来想了解什么？","どういたしまして。次は何を探しましょうか？"),List.of());
        if(intent.kind()==Kind.HELP)return done(help,List.of());
        if(intent.kind()==Kind.AVAILABILITY)return new Decision(new ChatResponse(tr(lang,"I don't have verified streaming availability by country in the catalog. Please check an official streaming service for your region.","目录中没有经过核实的分地区播放平台信息，请查询当地官方平台。","地域別の配信状況は登録されていません。お住まいの地域の公式配信サービスで確認してください。"),List.of(),"catalog"),false,evidence(context==null?null:load(context,lang)));
        if(ChatQueryPolicy.requiresWeb(message,history))return new Decision(new ChatResponse(ChatQueryPolicy.unavailable(lang),List.of(),"catalog"),false,evidence(context==null?null:load(context,lang)));
        Subject subject=null;
        String query=intent.query();
        if(query.isBlank()&&context==null&&intent.deictic()){
            for(int i=history.size()-1;i>=0;i--){
                ChatTurnRequest turn=history.get(i);
                if(!"user".equals(turn.role()))continue;
                CatalogIntent previous=CatalogIntent.parse(turn.content());
                if(!previous.deictic()&&!previous.query().isBlank()&&previous.kind()!=Kind.GREETING&&previous.kind()!=Kind.THANKS){query=previous.query();break;}
            }
        }
        // A newly named work overrides a stale open-card context. Context titles from clients are never trusted.
        if(!query.isBlank()){
            String type=switch(intent.kind()){case CAST,DIRECTOR,OST->"VIDEO";case MEMBERS,SONGS,AGENCY,GENERATION->"ARTIST";default->null;};
            List<SearchResultResponse> found=findByName(query,lang,type,intent.kind());
            if(found.isEmpty())found=preferType(findTitleInMessage(message,intent.kind()==Kind.SONGS?null:type),preferredType(intent.kind(),message));
            String titleQuery=query;
            List<SearchResultResponse> exact=found.stream().filter(row->normalize(row.title()).equals(normalize(titleQuery))).toList();
            if(exact.size()==1)subject=load(exact.get(0),lang);
            else if(found.size()==1)subject=load(found.get(0),lang);
            else if(found.size()>1)return done(tr(lang,"I found several titles. Which one do you mean?","找到多个结果，您指的是哪一个？","複数の作品が見つかりました。どれについて知りたいですか？"),found.stream().map(CatalogChatService::cardOf).toList());
            if(subject==null)return new Decision(new ChatResponse(tr(lang,"I couldn't find that title or artist in the catalog. Try its exact name, or open a content card and ask from there.","目录中未找到该作品或艺人。请提供准确名称，或从内容详情中提问。","その作品・アーティストは見つかりませんでした。正確な名前を入力するか、作品の詳細から質問してください。"),List.of(),"catalog"),false,Map.of());
        }else if(context!=null)subject=load(context,lang);
        if(context!=null&&subject==null&&query.isBlank())return done(tr(lang,"This content is no longer available in the catalog. Please reopen a content card.","此内容暂时无法查询，请重新打开内容卡片。","このコンテンツを取得できません。作品カードを開き直してください。"),List.of());
        if(intent.kind()==Kind.RECOMMEND&&!intent.similar()&&subject!=null&&subject.artist()!=null&&!"idol".equals(intent.domain()))return artistSongs(subject.artist(),lang);
        if(intent.kind()==Kind.RECOMMEND)return recommend(intent,subject,lang);
        if(subject==null){
            boolean lookup=intent.kind()!=Kind.DETAILS||intent.deictic();
            return new Decision(new ChatResponse(lookup?tr(lang,"Which title or artist do you mean? Tell me the name, or ask from its detail card.","您指的是哪部作品或哪位艺人？请提供名称，或从详情卡片中提问。","どの作品・アーティストについてですか？名前を教えるか、詳細カードから質問してください。"):help,List.of(),"catalog"),lookup,Map.of());
        }
        return facts(intent,subject,lang);
    }
    private Subject load(SearchResultResponse result,String lang){
        return load(new ChatContextRequest(switch(result.resultType()){case "SONG"->"song";case "ARTIST"->"idol";default->"movie";},result.domainId(),result.contentId(),null),lang);
    }
    private Subject load(ChatContextRequest context,String lang){
        try{
            Subject result=switch(Objects.toString(context.contentType(),"")){
                case "movie","drama"->positive(context.contentId())?new Subject(videos.getVideo(context.contentId(),lang),null,null):null;
                case "song"->positive(context.domainId())?new Subject(null,songs.getSong(context.domainId(),lang),null):null;
                case "idol"->positive(context.domainId())?new Subject(null,null,artists.getArtist(context.domainId(),lang)):null;
                default->null;
            };
            return result==null||result.video()==null&&result.song()==null&&result.artist()==null?null:result;
        }catch(EntityNotFoundException|IllegalArgumentException missing){return null;}
    }
    private Decision facts(CatalogIntent intent,Subject subject,String lang){
        VideoResponse v=subject.video();SongResponse s=subject.song();ArtistResponse a=subject.artist();
        String answer="";List<RecommendationResponse> cards=List.of(subject.card());
        switch(intent.kind()){
            case DIRECTOR->{if(v!=null&&!text(v.director()).isBlank())answer=label(lang,"Director","导演","監督")+text(v.director());}
            case CAST->{if(v!=null&&!safe(v.actors()).isEmpty())answer=label(lang,"Cast","演员","出演者")+safe(v.actors()).stream().limit(8).map(actor->text(actor.name())+(text(actor.characterName()).isBlank()?"":" ("+text(actor.characterName())+")")).collect(Collectors.joining(", "));else if(a!=null)answer=membersAnswer(a,lang);}
            case OST->{if(v!=null)return ost(v,lang);}
            case MEMBERS->{if(a!=null)answer=membersAnswer(a,lang);}
            case SONGS->{if(a!=null)return artistSongs(a,lang);if(v!=null)return ost(v,lang);}
            case ARTIST->{if(s!=null&&!text(s.artistName()).isBlank())answer=label(lang,"Artist","艺人","アーティスト")+text(s.artistName());}
            case AGENCY->{if(a!=null&&!text(a.agency()).isBlank())answer=label(lang,"Agency","经纪公司","所属事務所")+text(a.agency());}
            case GENERATION->{if(a!=null&&!text(a.generationName()).isBlank())answer=label(lang,"Generation","世代","世代")+text(a.generationName());}
            case RELEASE->{String date=v!=null?Objects.toString(v.releaseDate(),""):s!=null?Objects.toString(s.releaseDate(),""):Objects.toString(a.debutYear(),"");if(!date.isBlank())answer=label(lang,a!=null?"Debut":"Release",a!=null?"出道":"发行／上映",a!=null?"デビュー":"公開・リリース")+date;}
            case EPISODES->{if(v!=null){List<String> lines=new ArrayList<>();if(v.seasonCount()!=null)lines.add(label(lang,"Seasons","季数","シーズン数")+v.seasonCount());if(v.totalEpisodes()!=null)lines.add(label(lang,"Episodes","集数","話数")+v.totalEpisodes());answer=String.join("\n",lines);}}
            case RATING->{if(v!=null&&v.voteAverage()!=null&&v.voteCount()!=null&&v.voteCount()>0)answer=label(lang,"Catalog rating","目录评分","登録されている評価")+v.voteAverage().toPlainString()+" / 10 ("+v.voteCount()+" "+tr(lang,"votes","票","票")+")";}
            case GENRE->{String genres=v!=null?String.join(", ",safe(v.genres())):s!=null?join(s.genreMain(),s.genreSub()):text(a.genres());if(!genres.isBlank())answer=label(lang,"Genre","类型","ジャンル")+genres;if(s!=null&&!text(s.moodMain()).isBlank())answer+="\n"+label(lang,"Mood","氛围","ムード")+text(s.moodMain());}
            case SUMMARY,DETAILS->{String description=v!=null?text(v.description()):a!=null?text(a.description()):"";if(!description.isBlank())answer=clip(description,500);else if(s!=null)answer=text(s.title())+" — "+text(s.artistName())+(s.releaseDate()==null?"":" ("+s.releaseDate()+")")+(text(s.genreMain()).isBlank()?"":"\n"+label(lang,"Genre","类型","ジャンル")+text(s.genreMain()));}
            default->{}
        }
        if(answer.isBlank())answer=missing(lang);
        String resolved=v!=null?v.resolvedLanguage():s!=null?s.resolvedLanguage():a.resolvedLanguage();
        if("ko".equals(resolved)&&!"ko".equals(lang))answer+="\n\n"+tr(lang,"Some catalog text is only available in Korean.","部分目录内容目前仅有韩文。","一部の登録情報は韓国語のみです。");
        return done(clip(answer,1400),cards);
    }
    // 질문에서 뽑은 이름으로 찾는다. 출연진 질문("who is in X")인데 X 와 이름이 같은 그룹 · 아티스트가 있으면 그쪽을 먼저 쓴다
    private List<SearchResultResponse> findByName(String query,String lang,String type,Kind kind){
        final String lookup=normalize(query).equals("goblin")?"Guardian: The Lonely and Great God":query;
        if(kind==Kind.CAST){
            List<SearchResultResponse> exactArtists=searchArtists(lookup,lang).stream().filter(row->normalize(row.title()).equals(normalize(lookup))).toList();
            if(exactArtists.size()==1)return exactArtists;
        }
        Page<SearchResultResponse> page=search.searchExcludingFood(lookup,lang,type,PageRequest.of(0,4));
        List<SearchResultResponse> found=page==null?List.of():page.getContent();
        return found.isEmpty()&&kind==Kind.CAST?searchArtists(lookup,lang):preferType(found,preferredType(kind,query));
    }
    private List<SearchResultResponse> searchArtists(String query,String lang){
        Page<SearchResultResponse> page=search.searchExcludingFood(query,lang,"ARTIST",PageRequest.of(0,4));
        return page==null?List.of():page.getContent();
    }
    // 이름 앞뒤에 말이 붙어 이름을 못 뽑았을 때("What is Squid Game about?"), 질문 안에 통째로 들어 있는 카탈로그 제목을 찾는다. 가장 긴 제목이 이긴다
    private List<SearchResultResponse> findTitleInMessage(String message,String type){
        String scriptLang=scriptLanguage(message);
        Map<String,SearchResultResponse> matches=new LinkedHashMap<>();
        for(String word:keywords(message)){
            Page<SearchResultResponse> page=search.searchExcludingFood(word,scriptLang,type,PageRequest.of(0,20));
            if(page==null)continue;
            page.getContent().stream().filter(row->containsTitle(message,row.title())).forEach(row->matches.putIfAbsent(row.resultType()+"-"+row.domainId(),row));
        }
        int longest=matches.values().stream().mapToInt(row->normalize(row.title()).length()).max().orElse(0);
        return matches.values().stream().filter(row->normalize(row.title()).length()==longest).toList();
    }
    // 같은 이름이 여러 종류로 잡히면(그룹 SEVENTEEN · 노래 Seventeen) 질문 종류에 맞는 쪽만 남긴다
    private static List<SearchResultResponse> preferType(List<SearchResultResponse> found,String preferred){
        if(preferred==null||found.size()<2)return found;
        List<SearchResultResponse> kept=found.stream().filter(row->preferred.equals(row.resultType())).toList();
        return kept.isEmpty()?found:kept;
    }
    // 질문 종류별로 먼저 떠올릴 대상: 노래 목록 · 멤버 · 데뷔는 아티스트, 부른 사람은 노래, 출연진 · 감독 · OST 는 영상
    private static String preferredType(Kind kind,String message){
        return switch(kind){
            case SONGS,MEMBERS,AGENCY,GENERATION->"ARTIST";
            case ARTIST->"SONG";
            case CAST,DIRECTOR,OST,EPISODES,RATING->"VIDEO";
            case RELEASE->CatalogIntent.has(message,"debut|debuted|데뷔|出道|デビュー")?"ARTIST":null;
            default->null;
        };
    }
    // 제목 검색에 쓸 단어: 질문 단어 · 조사 · 짧은 말을 빼고 긴 단어부터 최대 4개. 띄어쓰기 없는 중국어 · 일본어는 끝 글자를 줄여 가며 시도한다
    private static List<String> keywords(String message){
        List<String> words=new ArrayList<>();
        for(String token:message.split("[^\\p{L}\\p{N}]+")){
            String word=token.replaceAll("(?:이랑|에서|에게|이야|은|는|이|가|을|를|에|의|랑|과|와|도|야)$","");
            if(word.codePointCount(0,word.length())<2||QUESTION_WORDS.contains(word.toLowerCase(Locale.ROOT)))continue;
            words.add(word);
            if(word.matches(".*[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}].*"))for(int cut=1;cut<=3&&word.length()-cut>=2;cut++)words.add(word.substring(0,word.length()-cut));
        }
        return words.stream().distinct().sorted(Comparator.comparingInt(String::length).reversed()).limit(4).toList();
    }
    private static final Set<String> QUESTION_WORDS=Set.of("who","what","when","where","which","how","many","much","does","did","do","is","are","was","were","the","an","in","of","about","by","for","to","me","tell","show","give","please","can","could","you","have","has","any","some","good","cast","actors","actor","members","member","director","directed","songs","song","tracks","ost","soundtrack","plot","story","summary","rating","score","episodes","seasons","agency","label","debut","debuted","released","release","generation","genre","mood","sings","sang","sing","stars","starring","plays","acted","recommend","similar","like","drama","dramas","movie","movies","누가","누구","누구야","알려줘","나와","줄거리","출연진","배우","멤버","감독","노래","추천해줘");
    // 질문 안에 제목이 통째로 들어 있는지 본다. 영문 제목은 단어 경계에서만, 한글 제목은 뒤에 조사가 붙어도 인정한다
    private static boolean containsTitle(String message,String title){
        String lowerTitle=text(title).toLowerCase(Locale.ROOT);
        List<String> parts=Arrays.stream(lowerTitle.split("[^\\p{L}\\p{N}]+")).filter(part->!part.isEmpty()).toList();
        if(parts.isEmpty()||normalize(title).length()<2)return false;
        String body=parts.stream().map(java.util.regex.Pattern::quote).collect(Collectors.joining("[^\\p{L}\\p{N}]*"));
        boolean ascii=lowerTitle.chars().allMatch(c->c<128);
        String regex=ascii?"(?<![a-z0-9])"+body+"(?![a-z0-9])":body;
        return java.util.regex.Pattern.compile(regex).matcher(message.toLowerCase(Locale.ROOT)).find();
    }
    // 검색 결과 제목을 질문과 같은 글자로 받기 위해 질문의 문자 종류로 언어를 고른다
    private static String scriptLanguage(String message){
        if(message.matches("(?s).*\\p{IsHangul}.*"))return "ko";
        if(message.matches("(?s).*[\\p{IsHiragana}\\p{IsKatakana}].*"))return "ja";
        if(message.matches("(?s).*\\p{IsHan}.*"))return "zh";
        return "en";
    }
    // 아티스트에 연결된 곡을 최대 6곡 보여준다 (곡이 없으면 정보 없음 안내)
    private Decision artistSongs(ArtistResponse a,String lang){
        List<RecommendationResponse> cards=safe(artists.getSongs(a.artistId(),lang)).stream().limit(6).map(CatalogChatService::cardOf).toList();
        if(cards.isEmpty())return done(missing(lang),List.of(cardOf(a)));
        return done(tr(lang,"Here are songs linked to this artist in the catalog:","以下是目录中关联到该艺人的歌曲：","このアーティストに登録されている楽曲です：")+"\n"+titles(cards),cards);
    }
    private static String missing(String lang){
        return tr(lang,"That detail is not recorded for this content yet. I can still help with its available story, people, songs or similar titles.","该内容暂未记录这项信息。我可以介绍已有的剧情、人物、歌曲或推荐相似作品。","その情報はまだ登録されていません。登録済みのあらすじ、人物、楽曲、似た作品については案内できます。");
    }
    // 그룹이면 현재 멤버 목록을, 솔로 아티스트면 솔로라는 답을 만든다 (멤버 정보가 없으면 빈 문자열)
    private String membersAnswer(ArtistResponse a,String lang){
        if(!Boolean.TRUE.equals(a.isGroup()))return tr(lang,"This is a solo artist, not a group.","这是个人艺人，并非组合。","このアーティストはグループではなくソロです。");
        List<MemberResponse> members=artists.getMembers(a.artistId(),lang,false);
        if(members.isEmpty())return "";
        return label(lang,"Current members","现任成员","現在のメンバー")+members.stream().limit(12).map(MemberResponse::name).map(CatalogChatService::text).collect(Collectors.joining(", "));
    }
    private Decision ost(VideoResponse video,String lang){
        List<RecommendationResponse> cards=safe(video.osts()).stream().limit(6).map(ost->new RecommendationResponse("song-"+ost.songId(),"song",ost.songId(),ost.contentId(),text(ost.title()),text(ost.artistName()),ost.albumImgUrl(),List.of("OST"),"",1,List.of("Connected OST"))).toList();
        return done(cards.isEmpty()?tr(lang,"No OST is linked to this title in the catalog yet.","目录中尚未关联这部作品的OST。","この作品に登録されたOSTはまだありません。"):tr(lang,"These OST tracks are linked to this title:","以下OST已关联到这部作品：","この作品に登録されているOSTです：")+"\n"+titles(cards),cards);
    }
    private Decision recommend(CatalogIntent intent,Subject source,String lang){
        if(intent.domain()==null&&source==null&&!intent.similar())return done(tr(lang,"Would you like a movie, drama, song, artist, or dish? Add a genre or mood so I can narrow it down.","想找电影、电视剧、歌曲、艺人还是菜品？提供类型或氛围可以缩小范围。","映画・ドラマ・曲・アーティスト・料理のどれを探しますか？ジャンルや雰囲気も教えてください。"),List.of());
        if(intent.similar()&&source==null)return done(tr(lang,"Which title or artist should I use as the starting point? Open a detail card or tell me its name.","您希望以哪部作品或哪位艺人为参考？请打开详情卡片或告诉我名称。","どの作品・アーティストに似たものを探しますか？詳細カードを開くか、名前を教えてください。"),List.of());
        String domain=intent.domain()!=null?intent.domain():source!=null?source.domain():"video";
        if(source!=null&&source.video()!=null&&(intent.withOst()||"song".equals(domain))){
            if(!intent.excludedMoods().isEmpty()||intent.mood()!=null||intent.songGenre()!=null||intent.year()!=null)return done(tr(lang,"I can show this title's linked OST, or search the song catalog with your mood, genre and year filters. Which would you prefer?","可以查看此作品的关联 OST，或按氛围、曲风、年份搜索全部歌曲。您想用哪一种？","この作品のOST一覧と、ムード・ジャンル・年による曲検索のどちらにしますか？"),List.of());
            return ost(source.video(),lang);
        }
        List<RecommendationResponse> results;
        if("song".equals(domain))results=recommendSongs(intent,source,lang);
        else if("idol".equals(domain))results=recommendArtists(intent,source,lang);
        else results=recommendVideos(intent,source,lang);
        if(results.isEmpty())return done(tr(lang,"No matching recommendations were found in the catalog. Try a different genre or another starting title.","目录中暂无符合条件的推荐，请尝试其他类型或参考作品。","条件に合う作品が見つかりませんでした。別のジャンルや基準の作品を試してください。"),List.of());
        if(intent.withOst()&&"video".equals(domain)){
            VideoResponse first=videos.getVideo(results.get(0).contentId(),lang);
            if(first!=null){Decision tracks=ost(first,lang);List<RecommendationResponse> connected=new ArrayList<>();connected.add(results.get(0));connected.addAll(tracks.response().suggestions().stream().limit(5).toList());return done(text(first.title())+"\n"+tracks.response().answer(),connected);}
        }
        String intro=source!=null&&intent.similar()?tr(lang,"Catalog picks similar to ","与以下内容相似的目录推荐：","こちらに似た登録コンテンツ：")+text(source.title()):tr(lang,"Here are matching catalog picks:","以下是符合条件的目录推荐：","条件に合う登録コンテンツです：");
        String details=results.stream().map(card->"• "+text(card.title())+(card.tags().isEmpty()?"":" — "+String.join(", ",card.tags()))+(card.description().isBlank()?"":"\n  "+clip(text(card.description()),130))).collect(Collectors.joining("\n"));
        String note = intent.lowerIntensity() ? tr(lang,"I excluded Horror and Thriller tags. The catalog does not measure fear intensity, so these are not guaranteed to feel less scary.","已排除恐怖和惊悚标签。目录没有恐怖程度数据，不能保证观看感受更轻松。","ホラー・スリラーのタグを除外しました。怖さの強度は未登録のため、怖くないと保証はできません。")
                : !intent.excludedMoods().isEmpty() ? tr(lang,"I excluded the requested mood tags; only songs with recorded mood labels are included.","已排除指定氛围，仅显示有已记录氛围标签的歌曲。","指定のムードを除外し、ムードが登録された曲のみを選びました。") : "";
        return done(intro+"\n"+tr(lang,"Based on stored genres, moods or linked metadata, not a subjective review.","依据已记录的类型、氛围或关联信息，并非主观影评。","登録済みのジャンル・ムード・関連情報に基づく候補です。主観的なレビューではありません。")+"\n"+note+"\n"+details,results);
    }
    private List<RecommendationResponse> recommendVideos(CatalogIntent intent,Subject source,String lang){
        VideoResponse seed=source==null?null:source.video();
        List<String> wanted=(!intent.genres().isEmpty()?intent.genres():seed==null?List.<String>of():safe(seed.genreCodes())).stream().filter(g->!intent.excludedGenres().contains(g)).toList();
        if(intent.similar()&&wanted.isEmpty()&&!intent.lowerIntensity())return List.of();
        String type=intent.videoType();
        VideoListFilter filter=new VideoListFilter(type,wanted,intent.year(),intent.year(),null,intent.withOst()?true:null,intent.excludedGenres());
        Page<VideoSummaryResponse> page=videos.getVideos(filter,lang,PageRequest.of(0,CANDIDATES,Sort.by(Sort.Order.desc("voteCount"),Sort.Order.asc("contentId"))));
        if(page==null)return List.of();
        return page.getContent().stream().filter(v->seed==null||!Objects.equals(v.contentId(),seed.contentId()))
                .filter(v->intent.excludedGenres().stream().noneMatch(code->safe(v.genreCodes()).contains(code)))
                .filter(v->wanted.isEmpty()||(!intent.genres().isEmpty()?safe(v.genreCodes()).containsAll(wanted):safe(v.genreCodes()).stream().anyMatch(wanted::contains)))
                .sorted(Comparator.comparingInt((VideoSummaryResponse v)->overlap(wanted,v.genreCodes())).reversed())
                .limit(6).map(CatalogChatService::cardOf).toList();
    }
    private List<RecommendationResponse> recommendSongs(CatalogIntent intent,Subject source,String lang){
        SongResponse seed=source==null?null:source.song();
        String genre=intent.songGenre()!=null?intent.songGenre():intent.similar()&&seed!=null?seed.genreMain():null;
        String inheritedMood=intent.mood()!=null?intent.mood():intent.similar()&&seed!=null?seed.moodMain():null;
        String mood=inheritedMood!=null&&intent.excludedMoods().contains(inheritedMood)?null:inheritedMood;
        if(intent.similar()&&genre==null&&mood==null&&intent.excludedMoods().isEmpty())return List.of();
        Pageable pageable=PageRequest.of(0,CANDIDATES,Sort.by(Sort.Order.desc("lastfmListeners"),Sort.Order.asc("songId")));
        Page<SongResponse> page=intent.excludedMoods().isEmpty()&&intent.year()==null?songs.getSongs(pageable,genre,mood,intent.withOst(),lang)
                :songs.getChatSongs(pageable,genre,mood,intent.withOst(),intent.excludedMoods(),intent.year(),lang);
        return page==null?List.of():page.getContent().stream().filter(s->seed==null||!Objects.equals(s.songId(),seed.songId()))
                .filter(s->intent.excludedMoods().isEmpty()||s.moodMain()!=null&&!intent.excludedMoods().contains(s.moodMain()))
                .filter(s->intent.year()==null||s.releaseDate()!=null&&s.releaseDate().getYear()==intent.year()).limit(6).map(CatalogChatService::cardOf).toList();
    }
    private List<RecommendationResponse> recommendArtists(CatalogIntent intent,Subject source,String lang){
        ArtistResponse seed=source==null?null:source.artist();
        String generation=intent.generation()!=null?intent.generation():intent.similar()&&seed!=null?seed.generation():null;
        String agency=intent.similar()&&seed!=null&&generation==null?seed.agencyGroup():null;
        if(intent.similar()&&generation==null&&text(agency).isBlank())return List.of();
        if(intent.year()!=null)return safe(artists.getDebutArtists(intent.year(),CANDIDATES,lang)).stream()
                .filter(a->seed==null||!Objects.equals(a.artistId(),seed.artistId()))
                .filter(a->generation==null||generation.equals(a.generation()))
                .filter(a->agency==null||agency.equals(a.agencyGroup()))
                .filter(a->!intent.groupsOnly()||Boolean.TRUE.equals(a.isGroup()))
                .filter(a->!intent.soloOnly()||Boolean.FALSE.equals(a.isGroup()))
                .limit(6).map(CatalogChatService::cardOf).toList();
        Page<ArtistResponse> page=artists.getArtists(PageRequest.of(0,CANDIDATES,Sort.by(Sort.Order.desc("lastfmListeners"),Sort.Order.asc("artistId"))),generation,agency,lang);
        return page==null?List.of():page.getContent().stream().filter(a->seed==null||!Objects.equals(a.artistId(),seed.artistId()))
                .filter(a->!intent.groupsOnly()||Boolean.TRUE.equals(a.isGroup())).filter(a->!intent.soloOnly()||Boolean.FALSE.equals(a.isGroup()))
                .limit(6).map(CatalogChatService::cardOf).toList();
    }
    private static int overlap(List<String> first,List<String> second){return (int)safe(second).stream().filter(first::contains).count();}
    private static boolean positive(Integer id){return id!=null&&id>0;}
    private static Map<String,Object> evidence(Subject subject){return subject==null?Map.of():Map.of("currentContent",subject.facts());}
    private static Decision done(String answer,List<RecommendationResponse> cards){return new Decision(new ChatResponse(answer,cards,"catalog"),true,Map.of());}
    private static String titles(List<RecommendationResponse> cards){return cards.stream().map(card->"• "+text(card.title())+(text(card.subtitle()).isBlank()?"":" — "+text(card.subtitle()))).collect(Collectors.joining("\n"));}
    private static String label(String lang,String en,String zh,String ja){return tr(lang,en,zh,ja)+": ";}
    private static String tr(String lang,String en,String zh,String ja){return switch(lang){case "zh"->zh;case "ja"->ja;default->en;};}
    private static String normalize(String s){return text(s).replaceAll("[^\\p{L}\\p{N}]","").toLowerCase(Locale.ROOT);}
    private static String join(String...values){return Arrays.stream(values).map(CatalogChatService::text).filter(s->!s.isBlank()).collect(Collectors.joining(", "));}
    private static String text(String value){if(value==null)return "";String clean=HtmlUtils.htmlUnescape(value).replaceAll("(?i)<br\\s*/?>","\n").replaceAll("<[^>]*>","").strip();return Set.of("N/A","Not available","현재준비중","준비중","null").contains(clean)?"":clean;}
    private static String clip(String value,int limit){return value.codePointCount(0,value.length())<=limit?value:value.substring(0,value.offsetByCodePoints(0,limit))+"…";}
    private static <T> List<T> safe(List<T> values){return values==null?List.of():values;}
    private static RecommendationResponse cardOf(VideoResponse v){return new RecommendationResponse("video-"+v.contentId(),v.type().toLowerCase(Locale.ROOT),v.contentId(),v.contentId(),text(v.title()),join(v.director()),v.posterUrl(),safe(v.genres()),clip(text(v.description()),280),1,List.of());}
    private static RecommendationResponse cardOf(VideoSummaryResponse v){return new RecommendationResponse("video-"+v.contentId(),v.type().toLowerCase(Locale.ROOT),v.contentId(),v.contentId(),text(v.title()),join(v.director()),v.posterUrl(),v.posterThumbUrl(),safe(v.genres()),clip(text(v.description()),280),1,List.of("Catalog genre match"),v.voteAverage(),v.voteCount());}
    private static RecommendationResponse cardOf(SongResponse s){return new RecommendationResponse("song-"+s.songId(),"song",s.songId(),s.contentId(),text(s.title()),text(s.artistName()),s.albumImgUrl(),Arrays.stream(new String[]{s.genreMain(),s.moodMain()}).filter(Objects::nonNull).toList(),"",1,List.of());}
    private static RecommendationResponse cardOf(ArtistResponse a){return new RecommendationResponse("artist-"+a.artistId(),"idol",a.artistId(),a.contentId(),text(a.name()),join(a.generationName(),a.agency()),a.repImgUrl(),List.of(),clip(text(a.description()),280),1,List.of());}
    private static RecommendationResponse cardOf(SearchResultResponse r){String kind=switch(r.resultType()){case "ARTIST"->"idol";case "SONG"->"song";default->"DRAMA".equals(r.subtype())?"drama":"movie";};String prefix=switch(kind){case "idol"->"artist";case "song"->"song";default->"video";};Integer id="video".equals(prefix)?r.contentId():r.domainId();return new RecommendationResponse(prefix+"-"+id,kind,r.domainId(),r.contentId(),text(r.title()),text(r.subtitle()),r.imageUrl(),List.of(),"",1,List.of());}
}

