package com.init.kwave.chat;

import com.init.kwave.chat.service.CatalogIntent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

    // 장르 없는 일반 추천 질문은 작품 제목 검색이 아니라 영상 추천이다 (A-02)
    @ParameterizedTest @ValueSource(strings={"Recommend a drama","recommend a movie","Can you recommend a good drama?","Recommend me a Korean drama",
            "추천해줘 드라마","드라마 추천해줘","드라마 추천해 주세요","推荐一部韩剧","推荐一部电影","おすすめの韓国ドラマは?","韓国ドラマをおすすめして"})
    void generalRecommendationWithoutGenreIsNotATitleSearch(String message){
        var intent=CatalogIntent.parse(message);
        assertThat(intent.kind()).isEqualTo(CatalogIntent.Kind.RECOMMEND);
        assertThat(intent.domain()).isEqualTo("video");
        assertThat(intent.query()).isEmpty();
    }

    // 드라마를 달라는 질문은 4개 언어 모두 드라마로 좁힌다
    @ParameterizedTest @ValueSource(strings={"Recommend a drama","추천해줘 드라마","推荐一部韩剧","おすすめの韓国ドラマは?"})
    void dramaRecommendationKeepsTheDramaType(String message){
        assertThat(CatalogIntent.parse(message).videoType()).isEqualTo("DRAMA");
    }

    // "누가 나와?" 류 질문은 출연진 질문이고 작품 제목만 남긴다 (A-03)
    @ParameterizedTest @CsvSource(delimiter='|', value={"Who is in Parasite?|Parasite","Who's in Parasite|Parasite","Who stars in Parasite?|Parasite",
            "cast of Parasite|Parasite","Parasite cast|Parasite","기생충 출연진 알려줘|기생충","寄生虫的演员有哪些|寄生虫","パラサイトの出演者は?|パラサイト"})
    void whoIsInQuestionsAskForTheCast(String message,String title){
        var intent=CatalogIntent.parse(message);
        assertThat(intent.kind()).isEqualTo(CatalogIntent.Kind.CAST);
        assertThat(intent.query()).isEqualTo(title);
    }

    // OST 를 부른 사람을 묻는 질문은 OST 질문이고 작품 제목만 남긴다 (A-03)
    @ParameterizedTest @CsvSource(delimiter='|', value={"Who sings the OST of Our Beloved Summer?|Our Beloved Summer","Who sang the OST of Our Beloved Summer|Our Beloved Summer",
            "OST of Our Beloved Summer|Our Beloved Summer","그 해 우리는 OST 알려줘|그 해 우리는"})
    void ostSingerQuestionsKeepOnlyTheTitle(String message,String title){
        var intent=CatalogIntent.parse(message);
        assertThat(intent.kind()).isEqualTo(CatalogIntent.Kind.OST);
        assertThat(intent.query()).isEqualTo(title);
    }

    // 장르 복수형 · K- 접두어 · 형용사가 붙은 일반 추천도 추천으로 읽는다
    @ParameterizedTest @ValueSource(strings={"Any good thrillers?","Can you recommend some K-dramas?","재밌는 영화 추천해줘","볼만한 드라마 있어?",
            "有什么好看的韩剧","推荐一首歌","おすすめの曲は?","何か面白い映画ある?"})
    void loosePhrasingsAreStillRecommendations(String message){
        var intent=CatalogIntent.parse(message);
        assertThat(intent.kind()).isEqualTo(CatalogIntent.Kind.RECOMMEND);
        assertThat(intent.query()).isEmpty();
    }

    // "<분류> like <제목>" 은 비슷한 작품 추천이다
    @Test void categoryLikeTitleIsASimilarityRequest(){
        var intent=CatalogIntent.parse("Songs like Hype Boy");
        assertThat(intent.similar()).isTrue();
        assertThat(intent.query()).isEqualTo("Hype Boy");
    }

    // 중국어 · 일본어 바로 뒤에 붙은 OST 도 OST 질문이고, 끝의 的 · の · は 는 제목에서 뺀다
    @ParameterizedTest @CsvSource(delimiter='|', value={"爱的迫降的OST|爱的迫降","愛の不時着のOSTは?|愛の不時着"})
    void ostGluedToCjkTitleKeepsOnlyTheTitle(String message,String title){
        var intent=CatalogIntent.parse(message);
        assertThat(intent.kind()).isEqualTo(CatalogIntent.Kind.OST);
        assertThat(intent.query()).isEqualTo(title);
    }

    // 부른 사람을 과거형 · 한국어로 물어도 가수 질문이다
    @ParameterizedTest @ValueSource(strings={"Who sang Hype Boy?","Hype Boy 누가 불렀어?"})
    void pastTenseSingerQuestionsAskForTheArtist(String message){
        assertThat(CatalogIntent.parse(message).kind()).isEqualTo(CatalogIntent.Kind.ARTIST);
    }

    // 'Ghost' 처럼 제목 안에 든 ost 글자는 지우지 않는다
    @Test void ostInsideAWordIsNotRemoved(){
        assertThat(CatalogIntent.parse("Who directed Ghost?").query()).isEqualTo("Ghost");
    }
}
