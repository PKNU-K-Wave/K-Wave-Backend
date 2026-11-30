package com.init.kwave.chat.service;

import com.init.kwave.chat.dto.*;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class ChatConversationStoreTest {
 ChatResponse cards(int count){return new ChatResponse("Server response",java.util.stream.IntStream.range(0,count).mapToObj(i->new RecommendationResponse("video-"+(100+i),"movie",100+i,100+i,"Title "+i,"",null,List.of(),"",1,List.of())).toList(),"catalog");}
 String token(ChatConversationStore store,String question,int count){return store.remember(store.plan(question,null,"","en"),cards(count),"en").conversationToken();}
 @Test void ordinalUsesServerCardsAndNotClientTitles(){var store=new ChatConversationStore();var token=token(store,"recommend movies",3);var p=store.plan("Who is in the second one?",null,token,"en");assertThat(p.context().contentId()).isEqualTo(101);assertThat(p.context().title()).isNull();assertThat(CatalogIntent.parse(p.message()).query()).isBlank();}
 @Test void singleResultCanBeReferencedWithIt(){var store=new ChatConversationStore();var p=store.plan("Who is in it?",null,token(store,"Parasite",1),"en");assertThat(p.context().contentId()).isEqualTo(100);}
 @Test void implicitRefinementUsesTheSinglePreviouslyViewedWork(){var store=new ChatConversationStore();var p=store.plan("Something less scary please",null,token(store,"Parasite",1),"en");assertThat(p.context().contentId()).isEqualTo(100);}
 @Test void bareNumberAndLastAreSelections(){var store=new ChatConversationStore();String t=token(store,"recommend movies",3);assertThat(store.plan("2",null,t,"en").context().contentId()).isEqualTo(101);assertThat(store.plan("the last",null,t,"en").context().contentId()).isEqualTo(102);}
 @Test void starterFirstIsNotAReferenceToAnExistingCard(){var store=new ChatConversationStore();assertThat(store.plan("What should I watch first?",null,"","en").clarification()).isNull();}
 @Test void quotedTitlesAreNotInterpretedAsOrdinals(){var store=new ChatConversationStore();var p=store.plan("Who directed \"The First One\"?",null,token(store,"movies",2),"en");assertThat(p.context()).isNull();assertThat(p.clarification()).isNull();}
 @Test void multipleResultsAskRatherThanSilentlyChooseFirst(){var store=new ChatConversationStore();assertThat(store.plan("Recommend something like this",null,token(store,"recommend movies",3),"en").clarification()).isNotNull();}
 @Test void expiredForgedOrOtherInstanceTokensCannotSupplyIds(){var store=new ChatConversationStore();assertThat(store.plan("Who is in the first one?",null,"forged","en").clarification()).isNotNull();var token=token(store,"movies",1);assertThat(new ChatConversationStore().plan("Who is in the first one?",null,token,"en").clarification()).isNotNull();assertThat(store.plan("Who is in the first one?",null,token,"ja").clarification()).isNotNull();}
 @Test void refinementsPreserveCategoryAndGenresButNotScaryPreference(){var store=new ChatConversationStore();var p=store.plan("Something less scary please",null,token(store,"recommend romance horror movies",3),"en");var i=CatalogIntent.parse(p.message());assertThat(i.videoType()).isEqualTo("MOVIE");assertThat(i.genres()).contains("ROMANCE").doesNotContain("HORROR");assertThat(i.excludedGenres()).contains("HORROR");}
 @Test void explicitCategorySwitchDoesNotLeakPreviousFilters(){var store=new ChatConversationStore();var p=store.plan("Recommend calm songs",null,token(store,"recommend horror movies",3),"en");var i=CatalogIntent.parse(p.message());assertThat(i.domain()).isEqualTo("song");assertThat(i.genres()).isEmpty();}
 @Test void immutableSnapshotsDoNotMoveWhenAnotherRequestCompletes(){var store=new ChatConversationStore();String first=token(store,"recommend movies",3);token(store,"recommend dramas",1);assertThat(store.plan("Who is in the third one?",null,first,"en").context().contentId()).isEqualTo(102);}
 @Test void oldestTokenIsEvictedAtBound(){var store=new ChatConversationStore();String first=token(store,"movies",1);for(int i=0;i<512;i++)token(store,"movies",1);assertThat(store.plan("Who is in the first one?",null,first,"en").clarification()).isNotNull();}
 @Test void timeExpiryRequiresNewSelection(){class Mutable extends Clock {long ms; public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId z){return this;}public Instant instant(){return Instant.ofEpochMilli(ms);}}var clock=new Mutable();var store=new ChatConversationStore(clock);String t=token(store,"movies",1);clock.ms=Duration.ofMinutes(16).toMillis();assertThat(store.plan("Who is in the first one?",null,t,"en").clarification()).isNotNull();}
}
