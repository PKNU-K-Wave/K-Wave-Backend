package com.init.kwave.song;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.content.entity.Category;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongOstRepository;
import com.init.kwave.song.repository.SongOstVideoRow;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.song.repository.SongScoreRow;
import com.init.kwave.video.entity.Video;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// 챗봇 비슷한 곡 찾기·곡 결과 OST 작품에 쓰는 조회를 실제 SQL 로 확인 (#165)
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:song-score;MODE=MySQL;DB_CLOSE_DELAY=-1", "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class SongScoreAndOstQueryTest {

    @Autowired
    TestEntityManager em;
    @Autowired
    SongRepository songs;
    @Autowired
    SongOstRepository songOsts;

    private Subcategory songType;
    private Subcategory dramaType;

    @Test
    void 곡_점수는_가수와_함께_읽고_점수가_없는_곡도_행은_나온다() {
        Artist artist = artist();
        Song drawer = song(artist, "서랍");
        drawer.updateGenreMood("Indie", null, Map.of("Indie", 0.36), "sad", Map.of("sad", 0.96, "calm", 0.95));
        song(artist, "점수 없는 곡");
        em.flush();
        em.clear();

        List<SongScoreRow> rows = songs.findAllScoreRows();

        assertThat(rows).hasSize(2);
        SongScoreRow row = rows.stream().filter(r -> r.title().equals("서랍")).findFirst().orElseThrow();
        assertThat(row.songId()).isEqualTo(drawer.getSongId());
        assertThat(row.contentId()).isEqualTo(drawer.getContent().getContentId());
        assertThat(row.artistId()).isEqualTo(artist.getArtistId());
        assertThat(row.moodScores()).containsEntry("sad", 0.96);
        assertThat(row.genreScores()).containsEntry("Indie", 0.36);
        assertThat(rows).filteredOn(r -> r.title().equals("점수 없는 곡")).singleElement()
                .satisfies(r -> assertThat(r.moodScores()).isNull());
    }

    @Test
    void 여러_곡의_OST_작품을_한_번에_곡마다_최근_작품_먼저_읽는다() {
        Artist artist = artist();
        Song drawer = song(artist, "서랍");
        Song other = song(artist, "다른 곡");
        Song notOst = song(artist, "OST 아닌 곡");
        Video older = drama("오래된 드라마", LocalDate.of(2016, 1, 1));
        Video newer = drama("그 해 우리는", LocalDate.of(2021, 12, 6));
        Video third = drama("호텔 델루나", LocalDate.of(2019, 7, 13));
        ost(older, drawer);
        ost(newer, drawer);
        ost(third, other);
        // OST 가 아닌 관계는 빠진다
        em.persist(ContentRelation.builder().sourceContentId(third.getContentId())
                .targetContentId(notOst.getContent().getContentId()).relationType("FOOD_IN").build());
        em.flush();
        em.clear();

        List<SongOstVideoRow> rows = songOsts.findOstVideosOfSongs(List.of(
                drawer.getContent().getContentId(), other.getContent().getContentId(), notOst.getContent().getContentId()));

        assertThat(rows).filteredOn(r -> r.songContentId().equals(drawer.getContent().getContentId()))
                .extracting(SongOstVideoRow::title).containsExactly("그 해 우리는", "오래된 드라마");
        assertThat(rows).filteredOn(r -> r.songContentId().equals(other.getContent().getContentId()))
                .singleElement().satisfies(r -> {
                    assertThat(r.contentId()).isEqualTo(third.getContentId());
                    assertThat(r.type()).isEqualTo("DRAMA");
                    assertThat(r.releaseDate()).isEqualTo(LocalDate.of(2019, 7, 13));
                });
        assertThat(rows).noneMatch(r -> r.songContentId().equals(notOst.getContent().getContentId()));
    }

    private Content content(boolean drama) {
        if (songType == null) {
            Category music = em.persist(Category.builder().code("MUSIC").build());
            songType = em.persist(Subcategory.builder().category(music).code("SONG").build());
            Category video = em.persist(Category.builder().code("VIDEO").build());
            dramaType = em.persist(Subcategory.builder().category(video).code("DRAMA").build());
        }
        return em.persist(Content.builder().subcategory(drama ? dramaType : songType).build());
    }

    private Artist artist() {
        return em.persist(Artist.builder().content(content(false)).name("10cm").externalArtistId("A0081").isGroup(false).build());
    }

    private Song song(Artist artist, String title) {
        return em.persist(Song.builder().content(content(false)).artist(artist).title(title).externalMusicId(title).build());
    }

    private Video drama(String title, LocalDate releaseDate) {
        return em.persist(Video.builder().content(content(true)).type("TV").title(title).releaseDate(releaseDate).build());
    }

    private void ost(Video video, Song song) {
        em.persist(ContentRelation.builder().sourceContentId(video.getContentId())
                .targetContentId(song.getContent().getContentId()).relationType("OST_OF").build());
    }
}
