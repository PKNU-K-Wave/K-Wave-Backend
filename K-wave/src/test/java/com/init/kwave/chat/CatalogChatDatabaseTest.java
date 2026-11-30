package com.init.kwave.chat;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.chat.client.OpenAiChatClient;
import com.init.kwave.chat.dto.*;
import com.init.kwave.chat.service.*;
import com.init.kwave.content.entity.*;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.search.service.SearchService;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.service.SongService;
import com.init.kwave.video.service.VideoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.*;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@DataJpaTest(properties={"spring.flyway.enabled=false","spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.datasource.url=jdbc:h2:mem:chat;MODE=MySQL;DB_CLOSE_DELAY=-1","spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa","spring.datasource.password="})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@Import({ChatService.class,CatalogChatService.class,SongService.class,TranslatedTitleLoader.class})
class CatalogChatDatabaseTest {
    @Autowired TestEntityManager em;
    @Autowired ChatService chat;
    @MockitoBean SearchService search;
    @MockitoBean VideoService videos;
    @MockitoBean ArtistService artists;
    @MockitoBean OpenAiChatClient llm;
    @MockitoBean GroundedDiscoveryService discovery;
    @MockitoBean FoodSceneChatService foodScenes;
    private Subcategory subcategory;
    private Content content(){if(subcategory==null){var category=em.persist(Category.builder().code("MUSIC").build());subcategory=em.persist(Subcategory.builder().category(category).code("SONG").build());}return em.persist(Content.builder().subcategory(subcategory).build());}
    private Artist artist(){return em.persist(Artist.builder().content(content()).name("Artist").externalArtistId("Artist").isGroup(false).build());}
    private Song song(Artist artist,String title,String genre,String mood,int listeners){var song=Song.builder().content(content()).artist(artist).title(title).externalMusicId(title).build();song.updateGenreMood(genre,null,null,mood,null);song.updateLastfmListeners(listeners);return em.persist(song);}
    @Test void recommendationUsesRealSqlGenreMoodAndListenerOrderingWithoutAnLlm(){
        var a=artist();song(a,"Calm ballad","Ballad","calm",100);song(a,"Dance hit","Dance","calm",999);song(a,"Sad ballad","Ballad","sad",500);em.flush();
        var response=chat.chat(new ChatRequest("please recommend calm ballad songs","en",null,List.of()));
        assertThat(response.responseMode()).isEqualTo("catalog");assertThat(response.suggestions()).extracting(item->item.title()).containsExactly("Calm ballad");verifyNoInteractions(llm);
    }
    @Test void similarSongQueryExcludesItsSourceAndOtherMoodsUsingRealIds(){
        var a=artist();var source=song(a,"Source","Dance","calm",200);var other=song(a,"Similar","Dance","calm",100);song(a,"Intense","Dance","intense",900);em.flush();
        var response=chat.chat(new ChatRequest("recommend music like this","en",new ChatContextRequest("song",source.getSongId(),source.getContent().getContentId(),"Forged name"),List.of()));
        assertThat(response.suggestions()).extracting(item->item.id()).containsExactly("song-"+other.getSongId());assertThat(response.suggestions().get(0).contentId()).isEqualTo(other.getContent().getContentId());assertThat(response.answer()).contains("Source").doesNotContain("Forged name");verifyNoInteractions(llm);
    }
    @Test void negativeMoodIsFilteredInSqlBeforeThePopularPageIsSelected(){
        var a=artist();
        for(int i=0;i<30;i++)song(a,"Sad hit "+i,"Dance","sad",1000+i);
        song(a,"Happy result","Dance","happy",1);
        song(a,"Unknown mood","Dance",null,9999);em.flush();
        var response=chat.chat(new ChatRequest("Recommend songs that are not sad","en",null,List.of()));
        assertThat(response.suggestions()).extracting(item->item.title()).containsExactly("Happy result");
        assertThat(response.answer()).contains("excluded the requested mood");
    }
}

