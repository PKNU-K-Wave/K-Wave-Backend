package com.init.kwave.chat.service;

import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.chat.dto.*;
import com.init.kwave.food.dto.*;
import com.init.kwave.food.service.*;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.song.service.SongService;
import com.init.kwave.trend.dto.*;
import com.init.kwave.trend.entity.TrendItemStatus;
import com.init.kwave.trend.service.*;
import com.init.kwave.video.service.VideoService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.net.URI;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/** Additional grounded routes. Model/index failure never replaces an existing catalog fact answer. */
@Service
@RequiredArgsConstructor
public class GroundedDiscoveryService {
    private final LocalSemanticSearch semantic;
    private final VideoService videos;
    private final SongService songs;
    private final ArtistService artists;
    private final FoodService foods;
    private final RecipeService recipes;
    private final TrendService trends;
    private final TrendItemService trendItems;
    private record FoodSnapshot(long expires,List<FoodResponse> rows) {}
    private final Map<String,FoodSnapshot> foodCache=new ConcurrentHashMap<>();

    public Optional<ChatResponse> answer(String message,String lang,ChatContextRequest context) {
        String q=message.toLowerCase(Locale.ROOT);
        CatalogIntent intent=CatalogIntent.parse(message);
        if(Set.of(CatalogIntent.Kind.GREETING,CatalogIntent.Kind.THANKS,CatalogIntent.Kind.HELP).contains(intent.kind()))return Optional.empty();
        if(CatalogIntent.has(q,"trending|trends?|hot now|popular now|유행|트렌드|요즘.*인기|流行|趋势|趨勢|トレンド"))return Optional.of(trendAnswer(q,lang));
        boolean foodContext=context!=null&&Set.of("food","recipe").contains(Objects.toString(context.contentType(),""));
        if(foodContext||intent.domain()==null&&(CatalogIntent.has(q,"foods?|recipes?|ingredients?|cook(?:ing)?|dishes|kimchi|bibimbap|tteokbokki|음식|레시피|요리|재료|김치|비빔밥|떡볶이|食谱|食譜|食材|菜谱|菜譜|料理|レシピ")||asksForFood(q,intent)))return Optional.of(foodAnswer(q,lang,context));
        // Never bypass resolution of a named subject or its detail context. Those remain authoritative.
        if(context!=null||intent.kind()!=CatalogIntent.Kind.RECOMMEND||intent.similar()||intent.withOst()||intent.domain()==null)return Optional.empty();
        if(intent.year()!=null||intent.lowerIntensity()||!intent.excludedMoods().isEmpty())return Optional.empty();
        if(message.matches(".*[\"“「『《].*"))return Optional.empty();
        boolean descriptive=CatalogIntent.has(q,"heartwarming|slow.burn|feel.good|visually stunning|thought.provoking|bittersweet|healing|set in|set by|about|featuring|여운|힐링|감동적인|治愈|治癒|余韻|心温まる");
        if(!intent.query().isBlank()&&!descriptive)return Optional.empty();
        List<LocalSemanticSearch.Hit> hits=semantic.search(message,lang,intent);
        if(hits.isEmpty()) {
            if(descriptive&&intent.genres().isEmpty()&&intent.songGenre()==null&&intent.mood()==null)return Optional.of(response(tr(lang,"I don't have a confident description match for that feeling yet. Which genre would you prefer, and is there a title I can use as a reference?","暂时没有足够可信的简介匹配。您喜欢哪种类型？可以提供一部参考作品吗？","その雰囲気に十分一致する紹介文を見つけられませんでした。希望のジャンルや参考作品を教えてください。"),List.of()));
            return Optional.empty();
        }
        List<RecommendationResponse> cards=new ArrayList<>();
        Set<String> ids=new HashSet<>();
        for(var hit:hits) {
            if(cards.size()==6)break;
            var d=hit.document();
            try {
                RecommendationResponse card;
                if(d.kind().equals("movie")||d.kind().equals("drama")) {
                    var v=videos.getVideo(d.contentId(),lang);
                    if(v==null||!v.type().equalsIgnoreCase(d.kind())||!safe(v.genreCodes()).containsAll(intent.genres())||intent.excludedGenres().stream().anyMatch(safe(v.genreCodes())::contains))continue;
                    card=new RecommendationResponse("video-"+v.contentId(),d.kind(),v.contentId(),v.contentId(),clean(v.title()),clean(v.director()),v.posterUrl(),safe(v.genres()),clip(clean(v.description()),280),(int)Math.round(hit.similarity()*100),List.of(reason(lang)));
                }else if(d.kind().equals("song")) {
                    var s=songs.getSong(d.domainId(),lang);
                    if(s==null||!Objects.equals(s.contentId(),d.contentId())||intent.songGenre()!=null&&!intent.songGenre().equals(s.genreMain())||intent.mood()!=null&&!intent.mood().equals(s.moodMain()))continue;
                    card=new RecommendationResponse("song-"+s.songId(),"song",s.songId(),s.contentId(),clean(s.title()),clean(s.artistName()),s.albumImgUrl(),nonempty(s.genreMain(),s.moodMain()),"",(int)Math.round(hit.similarity()*100),List.of(reason(lang)));
                }else {
                    var a=artists.getArtist(d.domainId(),lang);
                    if(a==null||!Objects.equals(a.contentId(),d.contentId())||intent.generation()!=null&&!intent.generation().equals(a.generation())||intent.groupsOnly()&&!Boolean.TRUE.equals(a.isGroup())||intent.soloOnly()&&!Boolean.FALSE.equals(a.isGroup()))continue;
                    card=new RecommendationResponse("artist-"+a.artistId(),"idol",a.artistId(),a.contentId(),clean(a.name()),clean(a.agency()),a.repImgUrl(),nonempty(a.generation()),clip(clean(a.description()),280),(int)Math.round(hit.similarity()*100),List.of(reason(lang)));
                }
                if(ids.add(card.id()))cards.add(card);
            }catch(EntityNotFoundException|IllegalArgumentException stale){/* An import may have removed a document since indexing. */}
        }
        if(cards.isEmpty())return Optional.empty();
        return Optional.of(response(tr(lang,"I matched your request against stored descriptions and metadata. These are suggestions, not verified judgments about a work's mood:","已根据目录简介和元数据匹配。这是检索推荐，并非对作品氛围的确定评价：","登録された紹介文と情報から探しました。作品の雰囲気を断定する評価ではなく、検索による候補です：")+"\n"+cards.stream().map(c->"• "+c.title()+(c.tags().isEmpty()?"":" — "+String.join(", ",c.tags()))+(c.description().isBlank()?"":"\n  "+clip(c.description(),160))).collect(Collectors.joining("\n")),cards));
    }
    private ChatResponse foodAnswer(String q,String lang,ChatContextRequest context) {
        if(CatalogIntent.has(q,"allerg(?:y|ies|ic|ens?)|safe to eat|pregnan(?:t|cy)|diabet(?:es|ic)|알레르기|임산부|당뇨|过敏|過敏|妊娠|アレルギー"))return response(tr(lang,"Catalog labels cannot guarantee allergen safety or medical suitability. Check the actual ingredients with the restaurant or a qualified professional.","目录标签不能保证过敏或医疗安全，请向餐厅或专业人士核实实际配料。","登録情報だけでアレルギーや医学的な安全性は保証できません。実際の材料をお店や専門家に確認してください。"),List.of());
        try {
            FoodDetailResponse food=null;
            boolean deictic=CatalogIntent.has(q,"this|that|it|its|이거|이 음식|이 요리|이 레시피|この|その|これ|それ|这个|這個|这道|這道");
            if(context==null||!deictic) {
                List<FoodResponse> rows=foodRows(lang);
                List<FoodResponse> matched=rows.stream().filter(f->containsName(q,f.name())||containsName(q,f.nameKo())||containsName(q,f.nameRomanized())).toList();
                if(matched.size()==1)food=foods.getFood(matched.get(0).foodId(),lang);
                else if(matched.size()>1)return response(tr(lang,"Which dish do you mean?","您指的是哪道菜？","どの料理についてですか？"),matched.stream().limit(6).map(GroundedDiscoveryService::foodCard).toList());
            }
            if(food==null&&context!=null) {
                if(!deictic&&CatalogIntent.has(q,"of|for|关于|關於|について"))return response(tr(lang,"Which dish do you mean? I couldn't match the newly named dish. Please give its exact name or open its detail card.","未找到新提到的菜品，请提供准确名称或打开详情卡片。","新しく指定された料理を特定できません。正確な名前を教えるか、詳細から質問してください。"),List.of());
                if("recipe".equals(context.contentType())&&positive(context.domainId()))return recipeAnswer(recipes.getRecipe(context.domainId(),lang),lang);
                if("food".equals(context.contentType())&&positive(context.contentId()))food=foods.getFood(context.contentId(),lang);
            }
            if(food!=null) {
                var card=foodCard(food);
                if(CatalogIntent.has(q,"recipe|cook|how.*make|레시피|요리|만드|食谱|食譜|做法|作り方|レシピ")) {
                    List<RecipeSummaryResponse> linked=safe(food.recipes());
                    if(linked.size()==1)return recipeAnswer(recipes.getRecipe(linked.get(0).recipeId(),lang),lang);
                    return response(linked.isEmpty()?tr(lang,"No recipe is linked to this dish yet.","此菜暂无关联食谱。","この料理に登録されたレシピはまだありません。"):tr(lang,"Choose a linked recipe:","请选择关联食谱：","関連するレシピを選んでください："),linked.stream().limit(6).map(GroundedDiscoveryService::recipeCard).toList());
                }
                String detail=CatalogIntent.has(q,"ingredients|재료|材料|配料|食材")?food.ingredients():CatalogIntent.has(q,"taste|맛|味道|味")?food.taste():CatalogIntent.has(q,"how.*eat|먹는|食べ方|吃法")?food.howToEat():food.description();
                return response(clean(food.name())+"\n"+(clean(detail).isBlank()?tr(lang,"This detail is not recorded.","尚未记录此信息。","この情報は登録されていません。"):clip(clean(detail),1000)),List.of(card));
            }
            if(CatalogIntent.has(q,"recommend|suggest|추천|推荐|推薦|おすすめ")||CatalogIntent.has(q,EAT_PHRASES)) {
                List<FoodResponse> rows=foodRows(lang);
                boolean vegetarian=CatalogIntent.has(q,"vegetarian|vegan|채식|비건|素食|ベジタリアン|ヴィーガン");
                if(CatalogIntent.has(q,"vegan|비건|ヴィーガン"))return response(tr(lang,"Vegetarian labels do not establish that a dish is vegan. Tell me a dish name so I can show its recorded ingredients.","素食标签不代表纯素，请提供菜名以查询已记录的配料。","ベジタリアン表示だけではヴィーガンか判断できません。料理名を教えてください。登録材料を案内します。"),List.of());
                boolean mild=CatalogIntent.has(q,"not spicy|non.spicy|mild|안 매|맵지|不辣|辛くない");
                Set<String> excluded=new HashSet<>();
                for(String[] pair:List.of(new String[]{"PORK","pork|돼지|猪肉|豚肉"},new String[]{"BEEF","beef|소고기|牛肉"},new String[]{"SEAFOOD","seafood|해산물|海鲜|海鮮|魚介"}))if(CatalogIntent.has(q,"no|without|avoid|제외|빼고|不要|なし")&&CatalogIntent.has(q,pair[1]))excluded.add(pair[0]);
                List<FoodResponse> filtered=rows.stream().filter(f->!vegetarian||Boolean.TRUE.equals(f.isVegetarian())).filter(f->!mild||f.spiceLevel()!=null&&f.spiceLevel()==0)
                        .filter(f->!excluded.contains("PORK")||Boolean.FALSE.equals(f.containsPork())).filter(f->!excluded.contains("BEEF")||Boolean.FALSE.equals(f.containsBeef())).filter(f->!excluded.contains("SEAFOOD")||Boolean.FALSE.equals(f.containsSeafood())).limit(6).toList();
                return response(filtered.isEmpty()?tr(lang,"No dishes have verified labels matching these filters. Try a dish name.","没有已确认标签符合条件的菜品，请尝试输入菜名。","条件に合うラベルが登録された料理は見つかりません。料理名を指定してください。"):tr(lang,"Based on stored food labels. Ingredients vary by recipe; verify them before eating:","根据已记录的饮食标签筛选。实际配料因食谱而异，请在食用前核实：","登録された料理ラベルから選びました。材料はレシピで変わるため、食べる前に確認してください："),filtered.stream().map(GroundedDiscoveryService::foodCard).toList());
            }
            return response(tr(lang,"Which dish or recipe do you mean? Try 'ingredients of kimchi' or ask from a food detail card.","想了解哪道菜或食谱？可以问泡菜的配料，或从菜品详情中提问。","どの料理・レシピですか？キムチの材料を聞くか、料理の詳細から質問してください。"),List.of());
        }catch(EntityNotFoundException missing){return response(tr(lang,"This food or recipe is no longer available. Reopen its detail card.","该菜品或食谱暂时无法查询，请重新打开详情。","料理・レシピが見つかりません。詳細を開き直してください。"),List.of());}
    }
    // "뭐 먹지?"류 구문: 음식 길로 보내고, 음식 길 안에서는 추천 질문으로 처리한다
    private static final String EAT_PHRASES="what (?:should|can|could) i eat|what to eat|뭐 ?먹|먹을 ?만한|吃什么|吃什麼|何を食べ";
    // 일반 음식 단어는 추천 질문일 때만 음식으로 본다 ("Who is in Let's Eat?" 같은 작품 질문을 뺏지 않게). "뭐 먹지"류 구문은 그 자체로 음식 질문
    private static boolean asksForFood(String q,CatalogIntent intent){
        if(CatalogIntent.has(q,EAT_PHRASES))return true;
        return intent.kind()==CatalogIntent.Kind.RECOMMEND&&CatalogIntent.has(q,"dish|meals?|cuisine|snacks?|desserts?|street food|한식|먹거리|간식|디저트|菜|美食|小吃|グルメ|食べ物|おやつ");
    }
    private synchronized List<FoodResponse> foodRows(String lang) {
        FoodSnapshot cached=foodCache.get(lang);if(cached!=null&&cached.expires()>System.currentTimeMillis())return cached.rows();
        List<FoodResponse> rows=new ArrayList<>();
        for(int page=0;page<10;page++) {var result=foods.getFoods(PageRequest.of(page,100,Sort.by("contentId")),new FoodListFilter(null,false,Set.of()),lang);if(result==null)break;rows.addAll(result.getContent());if(!result.hasNext())break;}
        List<FoodResponse> snapshot=List.copyOf(rows);foodCache.put(lang,new FoodSnapshot(System.currentTimeMillis()+300_000,snapshot));return snapshot;
    }
    private ChatResponse recipeAnswer(RecipeDetailResponse r,String lang) {
        if(r==null)return response(tr(lang,"Recipe not found.","未找到食谱。","レシピが見つかりません。"),List.of());
        String answer=tr(lang,"Recipe source: Ministry of Food and Drug Safety. Translations may fall back to the Korean original.","食谱来源：韩国食品医药品安全处。缺少翻译时显示韩文原文。","出典：韓国食品医薬品安全処。翻訳がない場合は韓国語の原文を表示します。")+"\n"+clean(r.name())+"\n"+tr(lang,"Ingredients: ","配料：","材料：")+clip(clean(r.ingredients()),600)+"\n"+safe(r.steps()).stream().limit(8).map(step->step.order()+". "+clip(clean(step.description()),200)).collect(Collectors.joining("\n"));
        return response(answer,List.of(new RecommendationResponse("food-recipe-"+r.recipeId(),"recipe",r.recipeId(),r.foodId(),clean(r.name()),"Recipe · 한국어",r.imageUrl(),List.of("Recipe"),"",1,List.of("MFDS recipe"))));
    }
    private ChatResponse trendAnswer(String q,String lang) {
        CatalogIntent intent=CatalogIntent.parse(q);
        if(q.matches(".*\\b(?:19|20)\\d{2}\\b.*"))return response(tr(lang,"Chat currently reads the latest stored trend snapshot, not historical charts. Use Time Machine for release-year browsing, or ask for current stored trends.","聊天目前仅查询最近存储的趋势，并非历史榜单。可通过时光机按发行年份浏览。","チャットは最新の保存済みトレンドを参照し、過去のチャートは検索しません。公開年別の作品はタイムマシンで探せます。"),List.of());
        if("MOVIE".equals(intent.videoType())||!intent.genres().isEmpty()||intent.songGenre()!=null||intent.mood()!=null)return response(tr(lang,"Stored trend charts cover Apple Music and Netflix TV, without genre-specific chart rankings. Would you like the overall chart, or catalog recommendations for your genre?","已存储的榜单涵盖 Apple Music 与 Netflix 电视节目，没有分类型榜单。想看总榜还是按类型推荐目录内容？","保存済みチャートはApple MusicとNetflixのTV番組で、ジャンル別順位はありません。総合チャートとジャンル別の作品候補のどちらを見ますか？"),List.of());
        TrendsResponse data=trends.getTrends(lang);
        List<String> lines=new ArrayList<>();List<ChatCitation> citations=new ArrayList<>();
        boolean music=CatalogIntent.has(q,"songs?|music|노래|음악|音楽|歌曲|音乐|音樂");
        boolean video=CatalogIntent.has(q,"netflix|dramas?|tv|넷플|드라마|ドラマ|电视剧|電視劇");
        if(music||video) {
            TrendChartSectionResponse chart=music?data.songs():data.netflix();
            String source=music?"Apple Music Korea":"Netflix Korea TV Top 10";
            for(var entry:safe(chart.entries()).stream().limit(5).toList()) {
                lines.add(entry.rank()+". "+clean(entry.title())+" — "+clean(entry.subtitle()));
                addCitation(citations,entry.externalUrl(),source);
            }
            return withSources(source+" · "+Objects.toString(chart.periodEnd(),"—")+"\n"+(lines.isEmpty()?tr(lang,"No chart is stored yet.","暂无已存储的榜单。","保存されたチャートはまだありません。"):String.join("\n",lines))+"\n"+tr(lang,"This is the latest stored chart, not a live ranking.","这是最近存储的榜单，并非实时排名。","最新の保存済みチャートであり、リアルタイム順位ではありません。"),citations);
        }
        boolean past=CatalogIntent.has(q,"past|old trends|지난|과거|过气|過氣|以前|過去");
        List<TrendItemResponse> items=past?safe(data.pastItems()):safe(data.items());
        List<TrendItemResponse> selected=items.stream().filter(i->past?i.status()==TrendItemStatus.PAST:i.status()==TrendItemStatus.ACTIVE&&i.badge()!=null&&!i.badge().name().equals("FADING")).limit(5).toList();
        for(var item:selected) {lines.add("• "+clean(item.name())+" — "+clip(clean(item.description()),200));var detail=trendItems.getItem(item.trendItemId(),lang);if(detail!=null)addCitation(citations,detail.referenceUrl(),clean(item.name()));}
        return withSources(tr(lang,"From stored weekly trend data, not real-time measurements:","根据已存储的每周趋势数据，并非实时测量：","保存済みの週間トレンド情報です。リアルタイム測定ではありません：")+"\n"+(lines.isEmpty()?tr(lang,"No classified items are available yet.","暂无已分类的项目。","分類済みの項目はまだありません。"):String.join("\n",lines)),citations);
    }
    private static ChatResponse withSources(String text,List<ChatCitation> sources) {
        StringBuilder answer=new StringBuilder(text);List<ChatCitation> located=new ArrayList<>();Set<String> urls=new HashSet<>();
        for(var source:sources) {
            if(!urls.add(source.url()))continue;
            answer.append('\n');int start=answer.codePointCount(0,answer.length());String marker="["+(located.size()+1)+"]";answer.append(marker).append(' ').append(source.title());
            located.add(new ChatCitation(source.url(),source.title(),start,start+marker.length()));
        }
        return new ChatResponse(answer.toString(),List.of(),"catalog",located);
    }
    private static void addCitation(List<ChatCitation> citations,String value,String title) {try{URI url=URI.create(value);if(Set.of("http","https").contains(url.getScheme())&&url.getHost()!=null&&url.getUserInfo()==null)citations.add(new ChatCitation(url.toString(),title,0,0));}catch(Exception ignored){}}
    private static RecommendationResponse foodCard(FoodResponse f){return new RecommendationResponse("food-"+f.foodId(),"food",f.foodId(),f.foodId(),clean(f.name()),clean(f.categoryName()),f.imageUrl(),nonempty(f.categoryName()),"",1,List.of("Stored food metadata"));}
    private static RecommendationResponse foodCard(FoodDetailResponse f){return new RecommendationResponse("food-"+f.foodId(),"food",f.foodId(),f.foodId(),clean(f.name()),clean(f.categoryName()),f.imageUrl(),nonempty(f.categoryName()),clip(clean(f.description()),280),1,List.of("Stored food metadata"));}
    private static RecommendationResponse recipeCard(RecipeSummaryResponse r){return new RecommendationResponse("food-recipe-"+r.recipeId(),"recipe",r.recipeId(),r.foodId(),clean(r.name()),"Recipe · 한국어",r.imageUrl(),List.of("Recipe"),"",1,List.of("Linked recipe"));}
    private static boolean positive(Integer i){return i!=null&&i>0;}
    static boolean containsName(String question,String name){String n=clean(name).toLowerCase(Locale.ROOT);if(n.length()<2)return false;return java.util.regex.Pattern.compile("(?<![\\p{L}\\p{N}])"+java.util.regex.Pattern.quote(n)+"(?![\\p{L}\\p{N}])").matcher(question).find()||n.codePoints().anyMatch(c->c>127)&&question.contains(n);}
    private static String reason(String lang){return tr(lang,"Semantic match to stored descriptions; filters applied","简介语义匹配，已应用筛选条件","紹介文の意味に基づく候補・条件適用済み");}
    private static ChatResponse response(String text,List<RecommendationResponse> cards){return new ChatResponse(text,cards,"catalog");}
    private static List<String> nonempty(String...values){return Arrays.stream(values).filter(Objects::nonNull).map(GroundedDiscoveryService::clean).filter(v->!v.isBlank()).toList();}
    static String clean(String s){return HtmlUtils.htmlUnescape(Objects.toString(s,"")).replaceAll("(?i)<br\\s*/?>","\n").replaceAll("<[^>]*>","").strip();}
    private static String clip(String text,int max){return text.codePointCount(0,text.length())>max?text.substring(0,text.offsetByCodePoints(0,max))+"…":text;}
    private static <T> List<T> safe(List<T> value){return value==null?List.of():value;}
    private static String tr(String lang,String en,String zh,String ja){return switch(lang){case "zh"->zh;case "ja"->ja;default->en;};}
}



