package com.init.kwave.favorite.service;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.favorite.dto.FavoriteResponse;
import com.init.kwave.favorite.entity.Favorite;
import com.init.kwave.favorite.repository.FavoriteRepository;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.VideoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FavoriteService {

    private final FavoriteRepository favoriteRepository;
    private final ContentRepository contentRepository;
    private final VideoRepository videoRepository;
    private final SongRepository songRepository;
    private final ArtistRepository artistRepository;
    private final FoodRepository foodRepository;

    // 찜 추가. 이미 찜한 콘텐츠면 지우고 새로 찜한 것으로 처리한다 (createdAt 이 항상 최근 찜 시각이 되게)
    @Transactional
    public void addFavorite(Integer userId, Integer contentId) {
        if (!contentRepository.existsById(contentId)) {
            throw new IllegalArgumentException("존재하지 않는 콘텐츠입니다: " + contentId);
        }
        favoriteRepository.deleteByUserIdAndContentId(userId, contentId);
        favoriteRepository.save(Favorite.builder()
                .userId(userId)
                .contentId(contentId)
                .createdAt(LocalDateTime.now())
                .build());
    }

    @Transactional
    public void removeFavorite(Integer userId, Integer contentId) {
        favoriteRepository.deleteByUserIdAndContentId(userId, contentId);
    }

    // 내 찜 목록을 최근 찜한 순으로 페이지 조회한다
    public Page<FavoriteResponse> getFavorites(Integer userId, Pageable pageable) {
        return favoriteRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(this::toResponse);
    }

    // content 의 subcategory 코드를 보고 영상/곡/아티스트/음식 중 어느 도메인인지 찾아 카드 정보를 채운다.
    // 곡·아티스트는 자기 PK(song_id/artist_id)가 content_id 와 달라서 역조회가 필요하다.
    private FavoriteResponse toResponse(Favorite favorite) {
        Integer contentId = favorite.getContentId();
        Content content = contentRepository.findById(contentId)
                .orElseThrow(() -> notFound(contentId));
        String code = content.getSubcategory().getCode();

        return switch (code) {
            case "MOVIE", "DRAMA" -> {
                Video video = videoRepository.findById(contentId).orElseThrow(() -> notFound(contentId));
                yield new FavoriteResponse(
                        contentId, code.toLowerCase(Locale.ROOT), contentId,
                        video.getTitle(), Objects.toString(video.getDirector(), ""),
                        video.getPosterUrl(), favorite.getCreatedAt());
            }
            case "SONG" -> {
                Song song = songRepository.findByContent_ContentId(contentId).orElseThrow(() -> notFound(contentId));
                yield new FavoriteResponse(
                        contentId, "song", song.getSongId(),
                        song.getTitle(), song.getArtist().getName(),
                        song.getAlbumImgUrl(), favorite.getCreatedAt());
            }
            case "ARTIST" -> {
                Artist artist = artistRepository.findByContent_ContentId(contentId).orElseThrow(() -> notFound(contentId));
                yield new FavoriteResponse(
                        contentId, "idol", artist.getArtistId(),
                        artist.getName(), Objects.toString(artist.getFandomName(), ""),
                        artist.getRepImgUrl(), favorite.getCreatedAt());
            }
            case "FOOD" -> {
                Food food = foodRepository.findById(contentId).orElseThrow(() -> notFound(contentId));
                yield new FavoriteResponse(
                        contentId, "food", contentId,
                        food.getName(), Objects.toString(food.getNameRomanized(), ""),
                        food.getImageUrl(), favorite.getCreatedAt());
            }
            default -> throw new IllegalStateException("알 수 없는 콘텐츠 유형입니다: " + code);
        };
    }

    private static IllegalStateException notFound(Integer contentId) {
        return new IllegalStateException("찜한 콘텐츠를 찾을 수 없습니다: " + contentId);
    }
}
