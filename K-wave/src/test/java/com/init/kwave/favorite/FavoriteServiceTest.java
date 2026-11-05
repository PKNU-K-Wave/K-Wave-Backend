package com.init.kwave.favorite;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.favorite.dto.FavoriteResponse;
import com.init.kwave.favorite.entity.Favorite;
import com.init.kwave.favorite.repository.FavoriteRepository;
import com.init.kwave.favorite.service.FavoriteService;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.VideoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FavoriteServiceTest {

    @Mock
    private FavoriteRepository favoriteRepository;
    @Mock
    private ContentRepository contentRepository;
    @Mock
    private VideoRepository videoRepository;
    @Mock
    private SongRepository songRepository;
    @Mock
    private ArtistRepository artistRepository;
    @Mock
    private FoodRepository foodRepository;

    @InjectMocks
    private FavoriteService service;

    @Test
    void 신규_찜을_저장한다() {
        when(contentRepository.existsById(10)).thenReturn(true);

        service.addFavorite(1, 10);

        ArgumentCaptor<Favorite> captor = ArgumentCaptor.forClass(Favorite.class);
        verify(favoriteRepository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(1);
        assertThat(captor.getValue().getContentId()).isEqualTo(10);
        assertThat(captor.getValue().getCreatedAt()).isNotNull();
    }

    @Test
    void 이미_찜한_콘텐츠는_지우고_새로_찜한_것으로_저장한다() {
        when(contentRepository.existsById(10)).thenReturn(true);

        service.addFavorite(1, 10);

        InOrder order = inOrder(favoriteRepository);
        order.verify(favoriteRepository).deleteByUserIdAndContentId(1, 10);
        order.verify(favoriteRepository).save(any(Favorite.class));
    }

    @Test
    void 존재하지_않는_콘텐츠를_찜하면_예외() {
        when(contentRepository.existsById(999)).thenReturn(false);

        assertThatThrownBy(() -> service.addFavorite(1, 999))
                .isInstanceOf(IllegalArgumentException.class);
        verify(favoriteRepository, never()).save(any());
    }

    @Test
    void 찜을_삭제한다() {
        service.removeFavorite(1, 10);

        verify(favoriteRepository).deleteByUserIdAndContentId(1, 10);
    }

    @Test
    void 영상_찜은_감독을_부제로_제목_포스터와_함께_내려준다() {
        Favorite favorite = Favorite.builder().userId(1).contentId(10).createdAt(LocalDateTime.now()).build();
        givenPage(favorite);
        givenContent(10, "DRAMA");
        Video video = mock(Video.class);
        when(video.getTitle()).thenReturn("오징어게임");
        when(video.getDirector()).thenReturn("황동혁");
        when(video.getPosterUrl()).thenReturn("poster.jpg");
        when(videoRepository.findById(10)).thenReturn(Optional.of(video));

        Page<FavoriteResponse> result = service.getFavorites(1, PageRequest.of(0, 20));

        FavoriteResponse response = result.getContent().get(0);
        assertThat(response.contentType()).isEqualTo("drama");
        assertThat(response.domainId()).isEqualTo(10);
        assertThat(response.title()).isEqualTo("오징어게임");
        assertThat(response.subtitle()).isEqualTo("황동혁");
    }

    @Test
    void 곡_찜은_songId를_domainId로_아티스트명을_부제로_내려준다() {
        Favorite favorite = Favorite.builder().userId(1).contentId(20).createdAt(LocalDateTime.now()).build();
        givenPage(favorite);
        givenContent(20, "SONG");
        Song song = mock(Song.class);
        Artist artist = mock(Artist.class);
        when(artist.getName()).thenReturn("H.O.T");
        when(song.getSongId()).thenReturn(5);
        when(song.getTitle()).thenReturn("Candy");
        when(song.getArtist()).thenReturn(artist);
        when(song.getAlbumImgUrl()).thenReturn("album.jpg");
        when(songRepository.findByContent_ContentId(20)).thenReturn(Optional.of(song));

        Page<FavoriteResponse> result = service.getFavorites(1, PageRequest.of(0, 20));

        FavoriteResponse response = result.getContent().get(0);
        assertThat(response.contentType()).isEqualTo("song");
        assertThat(response.domainId()).isEqualTo(5);
        assertThat(response.title()).isEqualTo("Candy");
        assertThat(response.subtitle()).isEqualTo("H.O.T");
    }

    @Test
    void 아티스트_찜은_artistId를_domainId로_팬덤명을_부제로_내려준다() {
        Favorite favorite = Favorite.builder().userId(1).contentId(30).createdAt(LocalDateTime.now()).build();
        givenPage(favorite);
        givenContent(30, "ARTIST");
        Artist artist = mock(Artist.class);
        when(artist.getArtistId()).thenReturn(7);
        when(artist.getName()).thenReturn("H.O.T");
        when(artist.getFandomName()).thenReturn("클럽 H.O.T.");
        when(artist.getRepImgUrl()).thenReturn("profile.jpg");
        when(artistRepository.findByContent_ContentId(30)).thenReturn(Optional.of(artist));

        Page<FavoriteResponse> result = service.getFavorites(1, PageRequest.of(0, 20));

        FavoriteResponse response = result.getContent().get(0);
        assertThat(response.contentType()).isEqualTo("idol");
        assertThat(response.domainId()).isEqualTo(7);
        assertThat(response.subtitle()).isEqualTo("클럽 H.O.T.");
    }

    @Test
    void 음식_찜은_contentId를_domainId로_로마자_표기를_부제로_내려준다() {
        Favorite favorite = Favorite.builder().userId(1).contentId(40).createdAt(LocalDateTime.now()).build();
        givenPage(favorite);
        givenContent(40, "FOOD");
        Food food = mock(Food.class);
        when(food.getName()).thenReturn("비빔밥");
        when(food.getNameRomanized()).thenReturn("Bibimbap");
        when(food.getImageUrl()).thenReturn("bibimbap.jpg");
        when(foodRepository.findById(40)).thenReturn(Optional.of(food));

        Page<FavoriteResponse> result = service.getFavorites(1, PageRequest.of(0, 20));

        FavoriteResponse response = result.getContent().get(0);
        assertThat(response.contentType()).isEqualTo("food");
        assertThat(response.domainId()).isEqualTo(40);
        assertThat(response.title()).isEqualTo("비빔밥");
        assertThat(response.subtitle()).isEqualTo("Bibimbap");
        assertThat(response.imageUrl()).isEqualTo("bibimbap.jpg");
    }

    private void givenPage(Favorite favorite) {
        when(favoriteRepository.findByUserIdOrderByCreatedAtDesc(any(), any()))
                .thenReturn(new PageImpl<>(List.of(favorite)));
    }

    private void givenContent(Integer contentId, String subcategoryCode) {
        Subcategory subcategory = mock(Subcategory.class);
        when(subcategory.getCode()).thenReturn(subcategoryCode);
        Content content = mock(Content.class);
        when(content.getSubcategory()).thenReturn(subcategory);
        when(contentRepository.findById(contentId)).thenReturn(Optional.of(content));
    }
}
