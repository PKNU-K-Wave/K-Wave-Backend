package com.init.kwave.chat.service;

import com.init.kwave.chat.dto.*;
import java.time.*;
import java.util.*;
import java.util.regex.*;

/** Opaque, expiring public-card snapshots. Never infer trusted IDs from assistant text. */
public final class ChatConversationStore {
    private record Snapshot(long expires, String language, List<ChatContextRequest> cards, String constraints) {}
    public record Plan(String message, ChatContextRequest context, ChatResponse clarification, String inherited) {}
    private final Map<String,Snapshot> snapshots = new LinkedHashMap<>();
    private final Clock clock;
    public ChatConversationStore(){this(Clock.systemUTC());}
    ChatConversationStore(Clock clock){this.clock=clock;}

    public synchronized Plan plan(String message, ChatContextRequest context, String token, String lang) {
        snapshots.values().removeIf(row->row.expires()<clock.millis());
        Snapshot state=token==null?null:snapshots.get(token);
        if(state!=null&&!state.language().equals(lang))state=null;
        Matcher reference=Pattern.compile("(?i)(?:the\\s+)?(first|second|third|fourth|fifth|sixth|last|[1-6](?:st|nd|rd|th)?)(?:\\s+(?:one|movie|drama|song|artist|result|pick))|第([一二三四五六1-6])(?:个|個|部|首)|([1-6])番目|첫\\s*번째|두\\s*번째|^\\s*[1-6]\\s*[?.!]*$|^(?:the\\s+)?(?:first|second|third|fourth|fifth|sixth|last)\\s*[?.!]*$").matcher(message);
        boolean ordinal=reference.find()&&!message.matches(".*[\"“「『《].*");
        CatalogIntent intent=CatalogIntent.parse(message);
        if(ordinal) {
            int index=ordinal(reference,state==null?0:state.cards().size());
            if(state==null||index<0||index>=state.cards().size())return new Plan(message,null,clarify(lang,true),"");
            context=state.cards().get(index);
            message=message.strip().matches("(?i)(?:the )?(?:first|second|third|fourth|fifth|sixth|last|[1-6])(?: one)?[?.!]*")?"tell me about this":reference.replaceFirst("this");
        } else if(context==null&&intent.deictic()&&intent.query().isBlank()) {
            if(state!=null&&state.cards().size()==1)context=state.cards().get(0);
            else if(state!=null&&!state.cards().isEmpty())return new Plan(message,null,clarify(lang,false),state.constraints());
            else if(token!=null&&!token.isBlank())return new Plan(message,null,clarify(lang,true),"");
        }
        String inherited=state==null?"":state.constraints();
        if(intent.year()!=null)inherited=inherited.replaceAll("\\s+in\\s+\\d{4}","");
        boolean refinement=CatalogIntent.has(message,"less|more|instead|without|not|another|and|덜|말고|빼고|더|不要|不太|更|以外|もっと|除外");
        if(refinement&&context==null&&intent.query().isBlank()&&state!=null&&state.cards().size()==1){
            ChatContextRequest card=state.cards().get(0);
            String domain=Set.of("movie","drama").contains(card.contentType())?"video":card.contentType();
            if(intent.domain()==null||intent.domain().equals(domain))context=card;
        }
        if(refinement&&!inherited.isBlank()&&intent.query().isBlank()) {
            CatalogIntent prior=CatalogIntent.parse(inherited);
            if(intent.domain()==null||Objects.equals(intent.domain(),prior.domain()))message=message+" "+inherited;
        }
        return new Plan(message,context,null,inherited);
    }
    public synchronized ChatResponse remember(Plan plan, ChatResponse response, String lang) {
        if(plan.clarification()!=null)return response;
        CatalogIntent intent=CatalogIntent.parse(plan.message());
        String constraints=intent.kind()==CatalogIntent.Kind.RECOMMEND?canonical(intent):plan.inherited();
        List<ChatContextRequest> cards=response.suggestions().stream().limit(6)
                .map(c->new ChatContextRequest(c.contentType(),c.domainId(),c.contentId(),null)).toList();
        String token=UUID.randomUUID().toString();
        snapshots.values().removeIf(row->row.expires()<clock.millis());
        while(snapshots.size()>=512)snapshots.remove(snapshots.keySet().iterator().next());
        snapshots.put(token,new Snapshot(clock.millis()+Duration.ofMinutes(15).toMillis(),lang,cards,constraints));
        return new ChatResponse(response.answer(),response.suggestions(),response.responseMode(),response.citations(),token,response.toolCalls());
    }
    private static String canonical(CatalogIntent i) {
        String domain=Objects.toString(i.domain(),"video");
        if(domain.equals("video"))domain="DRAMA".equals(i.videoType())?"drama":"MOVIE".equals(i.videoType())?"movie":"video";
        StringBuilder out=new StringBuilder("recommend ").append(domain).append(' ');
        i.genres().forEach(g->out.append(g.equals("SF")?"sci-fi":g).append(' '));
        i.excludedGenres().forEach(g->out.append("without ").append(g.equals("SF")?"sci-fi":g).append(' '));
        if(i.songGenre()!=null)out.append(i.songGenre()).append(' ');
        if(i.mood()!=null)out.append(i.mood()).append(' ');
        i.excludedMoods().forEach(m->out.append("not ").append(m).append(' '));
        if(i.generation()!=null)out.append(i.generation()).append(' ');
        if(i.groupsOnly())out.append("groups ");if(i.soloOnly())out.append("solo ");
        if(i.withOst())out.append("ost ");if(i.year()!=null)out.append("in ").append(i.year());
        return out.toString();
    }
    private static int ordinal(Matcher match,int count) {
        String value=match.group();
        if(value.toLowerCase(Locale.ROOT).contains("last"))return count-1;
        String[] words={"first","second","third","fourth","fifth","sixth"};
        for(int i=0;i<words.length;i++)if(value.toLowerCase(Locale.ROOT).contains(words[i]))return i;
        if(value.contains("첫"))return 0;if(value.contains("두"))return 1;
        if(match.group(2)!=null){int i="一二三四五六".indexOf(match.group(2));if(i>=0)return i;}
        Matcher digit=Pattern.compile("[1-6]").matcher(value);return digit.find()?Integer.parseInt(digit.group())-1:-1;
    }
    private static ChatResponse clarify(String lang,boolean expired) {
        String text=expired?switch(lang){case "zh"->"无法恢复该推荐。请重新打开内容卡片，或提供准确名称。";case "ja"->"その候補を復元できません。カードを開き直すか、正確な名前を教えてください。";default->"I cannot recover that pick. Reopen its card or tell me its exact name.";}
                :switch(lang){case "zh"->"您指哪一个推荐？请说第几个、提供名称，或打开内容卡片。";case "ja"->"どの候補ですか？番号・名前を教えるか、カードを開いてください。";default->"Which pick do you mean? Give its number or name, or open its card.";};
        return new ChatResponse(text,List.of(),"catalog");
    }
}
