package com.init.kwave.chat;

import com.init.kwave.artist.dto.*;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.chat.dto.*;
import com.init.kwave.chat.service.CatalogChatService;
import com.init.kwave.search.dto.SearchResultResponse;
import com.init.kwave.search.service.SearchService;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.service.SongService;
import com.init.kwave.video.dto.*;
import com.init.kwave.video.service.VideoService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import java.util.*;
import java.util.stream.IntStream;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class CatalogChatServiceTest {
    @Mock SearchService search; @Mock VideoService videos; @Mock ArtistService artists; @Mock SongService songs;
    @InjectMocks CatalogChatService catalog;
    private final ChatContextRequest context=new ChatContextRequest("movie",77,77,"Untrusted client title");
    @BeforeEach void defaults(){
        lenient().when(search.searchExcludingFood(anyString(),anyString(),nullable(String.class),any())).thenReturn(Page.empty());
        lenient().doReturn(Page.empty()).when(videos).getVideos(any(),anyString(),any());
        lenient().doReturn(Page.empty()).when(songs).getSongs(any(),nullable(String.class),nullable(String.class),anyBoolean(),anyString());
        lenient().doReturn(Page.empty()).when(artists).getArtists(any(),nullable(String.class),nullable(String.class),anyString());
    }
    private VideoResponse video(){VideoResponse v=mock(VideoResponse.class);lenient().when(v.contentId()).thenReturn(77);lenient().when(v.type()).thenReturn("MOVIE");lenient().when(v.title()).thenReturn("Parasite");lenient().when(v.genreCodes()).thenReturn(List.of("THRILLER"));lenient().when(v.genres()).thenReturn(List.of("Thriller"));lenient().when(v.resolvedLanguage()).thenReturn("en");lenient().doReturn(v).when(videos).getVideo(eq(77),anyString());return v;}
    private VideoSummaryResponse candidate(int id,String genre){VideoSummaryResponse v=mock(VideoSummaryResponse.class);lenient().when(v.contentId()).thenReturn(id);lenient().when(v.title()).thenReturn("Film "+id);lenient().when(v.type()).thenReturn("MOVIE");lenient().when(v.genreCodes()).thenReturn(List.of(genre));lenient().when(v.genres()).thenReturn(List.of(genre));return v;}
    private ArtistResponse artist(){ArtistResponse a=mock(ArtistResponse.class);lenient().when(a.artistId()).thenReturn(21);lenient().when(a.contentId()).thenReturn(201);lenient().when(a.name()).thenReturn("aespa");lenient().when(a.isGroup()).thenReturn(true);lenient().when(a.resolvedLanguage()).thenReturn("en");lenient().doReturn(a).when(artists).getArtist(eq(21),anyString());return a;}
    private SongResponse song(int id){SongResponse s=mock(SongResponse.class);lenient().when(s.songId()).thenReturn(id);lenient().when(s.contentId()).thenReturn(1000+id);lenient().when(s.title()).thenReturn("Song "+id);lenient().when(s.artistName()).thenReturn("aespa");lenient().when(s.resolvedLanguage()).thenReturn("en");return s;}
    private ChatResponse ask(String message,ChatContextRequest ctx){return catalog.answer(message,"en",ctx,List.of()).response();}
    @Test void genericRecommendationAsksForCategoryInsteadOfDefaultingToVideo(){
        assertThat(ask("recommend something",null).answer()).contains("movie, drama, song, artist, or dish");
        verifyNoInteractions(videos,songs,artists);
    }
    @Test void greetingsAndThanksDoNotHitTheDatabase(){assertThat(ask("hello",null).answer()).contains("Hi!");assertThat(ask("thanks",null).suggestions()).isEmpty();verifyNoInteractions(videos,songs,artists);verify(search,never()).searchExcludingFood(any(),any(),any(),any());}
    @Test void recommendsActualSimilarVideosAndExcludesSourceAndUnrelatedTitles(){video();doReturn(new PageImpl<>(List.of(candidate(77,"THRILLER"),candidate(88,"THRILLER"),candidate(99,"COMEDY")))).when(videos).getVideos(any(),eq("en"),any());var r=ask("please recommend me some video like this",context);assertThat(r.answer()).contains("Parasite","Film 88").doesNotContain("Untrusted");assertThat(r.suggestions()).extracting(x->x.contentId()).containsExactly(88);ArgumentCaptor<VideoListFilter> filter=ArgumentCaptor.forClass(VideoListFilter.class);ArgumentCaptor<Pageable> page=ArgumentCaptor.forClass(Pageable.class);verify(videos).getVideos(filter.capture(),eq("en"),page.capture());assertThat(filter.getValue().genres()).containsExactly("THRILLER");assertThat(page.getValue().getPageSize()).isEqualTo(24);verify(search,never()).searchExcludingFood(any(),any(),any(),any());}
    @Test void similarWithoutAnAnchorAsksForOneInsteadOfReturningRandomItems(){var r=ask("recommend videos like this",null);assertThat(r.answer()).contains("starting point");assertThat(r.suggestions()).isEmpty();verifyNoInteractions(videos,songs,artists);}
    @Test void directorAnswerUsesDatabaseFactNotGenericCards(){var v=video();when(v.director()).thenReturn("Bong Joon-ho");assertThat(ask("Who directed this movie?",context).answer()).isEqualTo("Director: Bong Joon-ho");}
    @Test void summaryCleansLineBreakMarkup(){var v=video();when(v.description()).thenReturn("A family.<br>Another family.");assertThat(ask("tell me about this movie",context).answer()).isEqualTo("A family.\nAnother family.");}
    @Test void absentFactsAreExplicitlyUnavailable(){var v=video();when(v.director()).thenReturn("N/A");assertThat(ask("who directed it",context).answer()).contains("not recorded").doesNotContain("N/A");}
    @Test void castAnswerIncludesNamesAndRoles(){var v=video();when(v.actors()).thenReturn(List.of(new ActorResponse(1,"Actor","배우",null,null,"Character","배역")));assertThat(ask("cast of this movie",context).answer()).contains("Actor (Character)");}
    @Test void connectedOstUsesSongDomainAndContentIds(){var v=video();when(v.osts()).thenReturn(List.of(new OstResponse(31,301,"Theme",21,"Artist",null,null)));var r=ask("show me its OST",context);assertThat(r.suggestions()).extracting(x->x.id()).containsExactly("song-31");assertThat(r.suggestions().get(0).contentId()).isEqualTo(301);assertThat(r.answer()).contains("Theme");}
    @Test void missingOstDoesNotTurnIntoRandomMusicRecommendations(){video();var r=ask("recommend an OST like this",context);assertThat(r.answer()).contains("No OST");verifyNoInteractions(songs);}
    @Test void memberAnswerUsesCurrentGroupMembers(){artist();doReturn(List.of(new MemberResponse(1,"Karina",null,null,1,false,null,null,null,null,null,null))).when(artists).getMembers(21,"en",false);assertThat(ask("members of this group",new ChatContextRequest("idol",21,201,null)).answer()).contains("Karina");verify(artists).getMembers(21,"en",false);}
    @Test void soloArtistsDoNotGetInventedGroupMembers(){var a=artist();when(a.isGroup()).thenReturn(false);assertThat(ask("members of this artist",new ChatContextRequest("idol",21,201,null)).answer()).contains("solo artist");verify(artists,never()).getMembers(anyInt(),anyString(),anyBoolean());}
    @Test void artistTrackAnswerIsCappedAtSix(){artist();doReturn(IntStream.rangeClosed(1,10).mapToObj(this::song).toList()).when(artists).getSongs(21,"en");var r=ask("show me this artist's songs",new ChatContextRequest("idol",21,201,null));assertThat(r.suggestions()).hasSize(6);assertThat(r.answer()).contains("Song 1").doesNotContain("Song 7");}
    @Test void namedArtistSongsResolveThroughArtistSearch(){artist();when(search.searchExcludingFood(eq("aespa"),eq("en"),eq("ARTIST"),any())).thenReturn(new PageImpl<>(List.of(new SearchResultResponse("ARTIST",null,21,201,"aespa",null,null))));doReturn(List.of(song(1))).when(artists).getSongs(21,"en");assertThat(ask("show me aespa songs",null).suggestions()).hasSize(1);}
    @Test void songArtistAndMoodComeFromStoredFields(){var s=song(1);doReturn(s).when(songs).getSong(1,"en");var ctx=new ChatContextRequest("song",1,1001,null);assertThat(ask("who sings this song",ctx).answer()).contains("Artist: aespa");when(s.genreMain()).thenReturn("Dance");when(s.moodMain()).thenReturn("intense");assertThat(ask("what genre is this",ctx).answer()).contains("Dance","intense");}
    @Test void generalRomanceRequestsUseTranslatedBoundedVideoQuery(){doReturn(new PageImpl<>(List.of(candidate(88,"ROMANCE")))).when(videos).getVideos(any(),eq("zh"),any());var r=catalog.answer("推荐爱情电视剧","zh",null,List.of()).response();assertThat(r.answer()).contains("目录推荐");ArgumentCaptor<VideoListFilter> c=ArgumentCaptor.forClass(VideoListFilter.class);verify(videos).getVideos(c.capture(),eq("zh"),any());assertThat(c.getValue().type()).isEqualTo("DRAMA");assertThat(c.getValue().genres()).containsExactly("ROMANCE");}
    @Test void moodAndGenreAreAppliedTogetherWithoutLlm(){doReturn(new PageImpl<>(List.of(song(2)))).when(songs).getSongs(any(),eq("Ballad"),eq("calm"),eq(false),eq("en"));assertThat(ask("recommend calm ballad songs",null).suggestions()).hasSize(1);verify(search,never()).searchExcludingFood(any(),any(),any(),any());}
    @Test void exclusionsAreCarriedToDbAndCheckedOnCandidates(){doReturn(new PageImpl<>(List.of(candidate(88,"HORROR"),candidate(99,"COMEDY")))).when(videos).getVideos(any(),eq("en"),any());assertThat(ask("recommend movies without horror",null).suggestions()).extracting(x->x.contentId()).containsExactly(99);}
    @Test void selfIsExcludedFromSimilarMusic(){var seed=song(1);when(seed.genreMain()).thenReturn("Dance");doReturn(seed).when(songs).getSong(1,"en");doReturn(new PageImpl<>(List.of(seed,song(2)))).when(songs).getSongs(any(),eq("Dance"),isNull(),eq(false),eq("en"));assertThat(ask("recommend songs like this",new ChatContextRequest("song",1,1001,null)).suggestions()).extracting(x->x.id()).containsExactly("song-2");}
    @Test void lessScaryExcludesSeedGenresAndExplainsTheProxy(){video();doReturn(new PageImpl<>(List.of(candidate(88,"HORROR"),candidate(99,"COMEDY")))).when(videos).getVideos(any(),eq("en"),any());var r=ask("Recommend a movie like this but less scary",context);assertThat(r.suggestions()).extracting(x->x.contentId()).containsExactly(99);assertThat(r.answer()).contains("not guaranteed");ArgumentCaptor<VideoListFilter> f=ArgumentCaptor.forClass(VideoListFilter.class);verify(videos).getVideos(f.capture(),eq("en"),any());assertThat(f.getValue().excludeGenres()).contains("HORROR","THRILLER");assertThat(f.getValue().genres()).isEmpty();}
    @Test void yearUsesTheActualDatabaseYearFilter(){doReturn(new PageImpl<>(List.of(candidate(99,"COMEDY")))).when(videos).getVideos(any(),eq("en"),any());ask("Recommend movies released in 2016",null);ArgumentCaptor<VideoListFilter> f=ArgumentCaptor.forClass(VideoListFilter.class);verify(videos).getVideos(f.capture(),eq("en"),any());assertThat(f.getValue().yearFrom()).isEqualTo(2016);assertThat(f.getValue().yearTo()).isEqualTo(2016);verify(search,never()).searchExcludingFood(any(),any(),any(),any());}
    @Test void generalDefinitionIsNotAnOstLookupEvenWithMovieContext(){assertThat(ask("What is an OST?",context).answer()).contains("Original Soundtrack");verifyNoInteractions(videos,songs,artists);}
    @Test void artistSimilarityUsesRealGeneration(){var a=artist();when(a.generation()).thenReturn("4세대");ArtistResponse other=mock(ArtistResponse.class);when(other.artistId()).thenReturn(22);when(other.contentId()).thenReturn(202);when(other.name()).thenReturn("Other");doReturn(new PageImpl<>(List.of(a,other))).when(artists).getArtists(any(),eq("4세대"),isNull(),eq("en"));assertThat(ask("recommend artists like this",new ChatContextRequest("idol",21,201,null)).suggestions()).extracting(x->x.id()).containsExactly("artist-22");}
    @Test void ambiguityAsksForClarificationWithoutGuessing(){when(search.searchExcludingFood(eq("Title"),eq("en"),isNull(),any())).thenReturn(new PageImpl<>(List.of(new SearchResultResponse("VIDEO","MOVIE",1,101,"Title A",null,null),new SearchResultResponse("VIDEO","DRAMA",2,102,"Title B",null,null))));var r=ask("Title",null);assertThat(r.answer()).contains("Which one");assertThat(r.suggestions()).hasSize(2);assertThat(r.suggestions().get(0).id()).isEqualTo("video-101");verifyNoInteractions(videos);}
    @Test void missingNamedTitleDoesNotReturnGenericPopularItems(){var r=ask("tell me about Nonexistent Title",null);assertThat(r.answer()).contains("couldn't find");assertThat(r.suggestions()).isEmpty();verifyNoInteractions(videos,songs,artists);}
    @Test void aNewNamedTitleOverridesTheOldContext(){video();var newer=candidate(88,"THRILLER");when(search.searchExcludingFood(eq("New Title"),eq("en"),isNull(),any())).thenReturn(new PageImpl<>(List.of(new SearchResultResponse("VIDEO","MOVIE",88,88,"New Title",null,null))));VideoResponse v=mock(VideoResponse.class);when(v.contentId()).thenReturn(88);when(v.type()).thenReturn("MOVIE");when(v.title()).thenReturn("New Title");when(v.description()).thenReturn("New summary");doReturn(v).when(videos).getVideo(88,"en");assertThat(ask("tell me about New Title",context).answer()).isEqualTo("New summary");verify(videos,never()).getVideo(77,"en");}
    @Test void followUpResolvesUserHistoryNotAssistantInventedTitles(){video();when(search.searchExcludingFood(eq("Parasite"),eq("en"),isNull(),any())).thenReturn(new PageImpl<>(List.of(new SearchResultResponse("VIDEO","MOVIE",77,77,"Parasite",null,null))));doReturn(new PageImpl<>(List.of(candidate(88,"THRILLER")))).when(videos).getVideos(any(),eq("en"),any());var r=catalog.answer("recommend videos like this","en",null,List.of(new ChatTurnRequest("user","Parasite"),new ChatTurnRequest("assistant","Invented title"))).response();assertThat(r.suggestions()).extracting(x->x.contentId()).containsExactly(88);}
    @Test void unsupportedLocationsDoNotSearchGenericWordsOrReturnCards(){var r=ask("Where was it filmed?",null);assertThat(r.answer()).contains("couldn't verify");assertThat(r.suggestions()).isEmpty();verify(search,never()).searchExcludingFood(any(),any(),any(),any());}
    @Test void streamingIsNotConfusedWithFilmingLocation(){assertThat(ask("where can I watch this movie",null).answer()).contains("streaming availability");}
    @Test void invalidContextIdsAreHandledWithoutInventingMetadata(){assertThat(ask("tell me about this movie",new ChatContextRequest("movie",0,-1,"FAKE")).answer()).contains("no longer available").doesNotContain("FAKE");}
    @Test void deletedContextIsHandledAsMissing(){when(videos.getVideo(77,"en")).thenThrow(new EntityNotFoundException("gone"));assertThat(ask("who directed this movie",context).answer()).contains("no longer available");}
    @Test void databaseOutagesAreNotDisguisedAsNoResults(){when(videos.getVideo(77,"en")).thenThrow(new IllegalStateException("database unavailable"));assertThatThrownBy(()->ask("who directed this movie",context)).isInstanceOf(IllegalStateException.class);}
    @Test void episodeFactsAreNotGuessed(){var v=video();when(v.totalEpisodes()).thenReturn(16);when(v.seasonCount()).thenReturn(1);assertThat(ask("how many episodes does it have",context).answer()).contains("Episodes: 16","Seasons: 1");}
    @Test void koreanFallbackIsDisclosed(){var v=video();when(v.description()).thenReturn("한국어 줄거리");when(v.resolvedLanguage()).thenReturn("ko");assertThat(ask("tell me about this movie",context).answer()).contains("한국어 줄거리","only available in Korean");}
    @Test void endingQuestionsDoNotBecomeHappyMusicOrRandomRecommendations(){video();assertThat(ask("does this movie have a happy ending",context).answer()).contains("not recorded");verify(videos,never()).getVideos(any(),any(),any());verifyNoInteractions(songs);}

    // 그룹에 대해 "who is in" 으로 물으면 작품이 없을 때 아티스트로 다시 찾아 멤버를 답한다
    @Test void whoIsInAGroupAnswersMembersWhenNoVideoMatches(){
        artist();
        when(search.searchExcludingFood(eq("aespa"),eq("en"),eq("ARTIST"),any())).thenReturn(new PageImpl<>(List.of(new SearchResultResponse("ARTIST",null,21,201,"aespa",null,null))));
        doReturn(List.of(new MemberResponse(1,"Karina",null,null,1,false,null,null,null,null,null,null))).when(artists).getMembers(21,"en",false);
        assertThat(ask("Who is in aespa?",null).answer()).contains("Karina");
    }

    // 그룹과 같은 이름의 영상(다큐 등)이 있어도 "who is in" 은 그룹 멤버를 먼저 답한다
    @Test void whoIsInPrefersTheGroupOverAVideoWithTheSameName(){
        artist();
        when(search.searchExcludingFood(eq("aespa"),eq("en"),eq("ARTIST"),any())).thenReturn(new PageImpl<>(List.of(new SearchResultResponse("ARTIST",null,21,201,"aespa",null,null))));
        doReturn(List.of(new MemberResponse(1,"Karina",null,null,1,false,null,null,null,null,null,null))).when(artists).getMembers(21,"en",false);
        assertThat(ask("Who is in aespa?",null).answer()).contains("Karina");
        verify(search,never()).searchExcludingFood(eq("aespa"),eq("en"),eq("VIDEO"),any());
    }

    // 이름 앞뒤에 말이 붙어 이름을 못 뽑아도 질문 안에 통째로 든 제목을 찾아 답한다
    @Test void findsATitleWrittenInsideALongerQuestion(){
        var v=video();
        when(v.description()).thenReturn("A family story.");
        when(search.searchExcludingFood(eq("Parasite"),eq("en"),isNull(),any())).thenReturn(new PageImpl<>(List.of(new SearchResultResponse("VIDEO","MOVIE",77,77,"Parasite",null,null))));
        assertThat(ask("What is Parasite about, in short?",null).answer()).isEqualTo("A family story.");
    }

    // 영상에 대해 "어떤 노래가 나와?" 라고 물으면 연결된 OST 로 답한다
    @Test void songsOfAVideoAreItsOst(){
        var v=video();
        when(v.osts()).thenReturn(List.of(new OstResponse(31,301,"Theme",21,"Artist",null,null)));
        assertThat(ask("What songs are in this drama?",context).suggestions()).extracting(x->x.id()).containsExactly("song-31");
    }

    // 아티스트 이름을 넣어 노래를 추천해 달라면 그 아티스트의 곡을 보여준다
    @Test void recommendingSongsOfANamedArtistListsTheirSongs(){
        artist();
        when(search.searchExcludingFood(eq("aespa"),eq("en"),isNull(),any())).thenReturn(new PageImpl<>(List.of(new SearchResultResponse("ARTIST",null,21,201,"aespa",null,null))));
        doReturn(List.of(song(1),song(2))).when(artists).getSongs(21,"en");
        assertThat(ask("Recommend songs by aespa",null).suggestions()).extracting(x->x.id()).containsExactly("song-1","song-2");
    }
}
