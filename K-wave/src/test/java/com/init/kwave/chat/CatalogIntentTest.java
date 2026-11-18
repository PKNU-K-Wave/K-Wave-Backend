package com.init.kwave.chat;

import com.init.kwave.chat.service.CatalogIntent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.*;

class CatalogIntentTest {
    @ParameterizedTest @ValueSource(strings={"please recommend me some video like this","recommend a film similar to this","이 영화랑 비슷한 거 추천해줘","この作品に似た映画をおすすめして","推荐类似这个的视频"})
    void contextRecommendationsDoNotSearchTheWholeQuestion(String message){
        var intent=CatalogIntent.parse(message);assertThat(intent.kind()).isEqualTo(CatalogIntent.Kind.RECOMMEND);assertThat(intent.similar()).isTrue();assertThat(intent.query()).isEmpty();
    }
    @ParameterizedTest @ValueSource(strings={"romance drama","please recommend romance drama","Do you have any romantic movies?"})
    void commonGenreRequestsBecomeFilteredRecommendations(String message){var i=CatalogIntent.parse(message);assertThat(i.kind()).isEqualTo(CatalogIntent.Kind.RECOMMEND);assertThat(i.genres()).contains("ROMANCE");assertThat(i.query()).isEmpty();}
    @ParameterizedTest @ValueSource(strings={"Who directed Parasite?","the director of Parasite","tell me the director of Parasite","Parasite 감독 알려줘"})
    void extractsSpecificNamedTitle(String message){assertThat(CatalogIntent.parse(message).query()).isEqualTo("Parasite");}
    @Test void quotePreservesWordsThatOtherwiseLookLikeGenres(){assertThat(CatalogIntent.parse("Who directed \"Love Story\"?").query()).isEqualTo("Love Story");}
    @Test void exclusionsAreNotPositiveGenrePreferences(){var i=CatalogIntent.parse("recommend horror movies without comedy");assertThat(i.genres()).containsExactly("HORROR");assertThat(i.excludedGenres()).containsExactly("COMEDY");}
    @Test void moodAndMusicGenreRemainSeparate(){var i=CatalogIntent.parse("recommend calm ballad songs");assertThat(i.domain()).isEqualTo("song");assertThat(i.songGenre()).isEqualTo("Ballad");assertThat(i.mood()).isEqualTo("calm");}
    @Test void noSubstringIntentMatchesInsideTitles(){assertThat(CatalogIntent.parse("Chiikawa").kind()).isEqualTo(CatalogIntent.Kind.DETAILS);assertThat(CatalogIntent.parse("With You").deictic()).isFalse();}
    @Test void ostStarterKeepsTheVideoDomain(){var i=CatalogIntent.parse("Recommend a drama and its OST");assertThat(i.domain()).isEqualTo("video");assertThat(i.withOst()).isTrue();assertThat(i.query()).isEmpty();}
    @Test void generationFilterUsesStoredClassification(){assertThat(CatalogIntent.parse("recommend 4th generation idol groups").generation()).isEqualTo("4세대");}
    @Test void generationRequestsAreNotMistakenForWorkNames(){var i=CatalogIntent.parse("recommend 4th generation idol groups");assertThat(i.query()).isEmpty();assertThat(i.groupsOnly()).isTrue();}
    @Test void dislikesAreExcludedInsteadOfRecommended(){var i=CatalogIntent.parse("I don't like horror movies");assertThat(i.genres()).isEmpty();assertThat(i.excludedGenres()).containsExactly("HORROR");}
    @Test void sciFiUsesTheActualDatabaseCode(){assertThat(CatalogIntent.parse("recommend sci-fi movies").genres()).containsExactly("SF");}
    @ParameterizedTest @ValueSource(strings={"推荐一些电影","请给我推荐电影","映画をおすすめして","おすすめの映画","영화 추천해줘","노래 좀 추천해줘"})
    void genericAsianRecommendationsDoNotBecomeTitleQueries(String message){assertThat(CatalogIntent.parse(message).kind()).isEqualTo(CatalogIntent.Kind.RECOMMEND);assertThat(CatalogIntent.parse(message).query()).isEmpty();}
}
