package com.init.kwave.chat;

import com.init.kwave.chat.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.*;

class ChatConstraintTest {
 @ParameterizedTest @ValueSource(strings={"I want a Korean drama","I'd like a movie","I'm looking for Korean movies","I would like to watch a movie","I feel like some music"})
 void naturalBrowsingPhrasesDoNotBecomeTitles(String q){var i=CatalogIntent.parse(q);assertThat(i.kind()).isEqualTo(CatalogIntent.Kind.RECOMMEND);assertThat(i.query()).isBlank();}
 @ParameterizedTest @ValueSource(strings={"Recommend a movie like this but less scary","Something less scary please","Recommend not too scary movies","덜 무서운 영화 추천해줘","不太恐怖的电影推荐","あまり怖くない映画をおすすめして"})
 void comparativeFearExcludesRatherThanSelectsHorror(String q){var i=CatalogIntent.parse(q);assertThat(i.kind()).isEqualTo(CatalogIntent.Kind.RECOMMEND);assertThat(i.genres()).doesNotContain("HORROR","THRILLER");assertThat(i.excludedGenres()).contains("HORROR","THRILLER");assertThat(i.lowerIntensity()).isTrue();}
 @ParameterizedTest @ValueSource(strings={"Recommend songs that are not sad","less sad music","슬픈 말고 노래 추천","悲しい以外の曲をおすすめして","不要忧伤的歌曲"})
 void negativeMoodsAreStructured(String q){var i=CatalogIntent.parse(q);assertThat(i.excludedMoods()).contains("sad");assertThat(i.mood()).isNull();assertThat(i.domain()).isEqualTo("song");assertThat(i.query()).isBlank();}
 @Test void namedSimilarityKeepsSubjectSeparateFromConstraints(){var i=CatalogIntent.parse("Recommend movies like Parasite but less scary");assertThat(i.query()).isEqualTo("Parasite");assertThat(i.excludedGenres()).contains("HORROR");}
 @Test void yearUsesAFilterNotATitle(){var i=CatalogIntent.parse("Recommend Korean movies released in 2016");assertThat(i.query()).isBlank();assertThat(i.year()).isEqualTo(2016);}
 @Test void numericFilmTitlesAreNotConsumedAsYearFilters(){var i=CatalogIntent.parse("Who directed 1987?");assertThat(i.query()).isEqualTo("1987");assertThat(i.year()).isNull();assertThat(CatalogIntent.parse("Recommend 2016 Korean movies").year()).isEqualTo(2016);}
 @Test void chineseRomanceStaysInVideoGenre(){var i=CatalogIntent.parse("推荐一部浪漫的韩国电影");assertThat(i.genres()).contains("ROMANCE");assertThat(i.domain()).isEqualTo("video");}
 @Test void negativeRomanceMovieIsNotAMusicMood(){var i=CatalogIntent.parse("recommend movies without romantic scenes");assertThat(i.excludedGenres()).contains("ROMANCE");assertThat(i.mood()).isNull();}
 @Test void pronounTheyDoesNotBecomeArtistTitle(){assertThat(CatalogIntent.parse("What generation are they?").query()).isBlank();}
 @Test void noSpoilersCanStillResolveTitle(){assertThat(CatalogIntent.parse("Tell me about Parasite without spoilers").query()).isEqualTo("Parasite");}
 @Test void namedOstQuestionIsNotConfusedWithDefinition(){assertThat(ChatAnswerPolicy.answer("What is the OST of Parasite?","en")).isEmpty();}
 @Test void unsupportedCombinedConstraintsAreNotSilentlyIgnored(){assertThat(ChatAnswerPolicy.answer("Recommend less sad movies","en")).isPresent();assertThat(ChatAnswerPolicy.answer("Recommend vegetarian food in this movie","en")).isPresent();}
 @ParameterizedTest @ValueSource(strings={"What is an OST?","OST가 뭐야?","OST是什么?","OSTとは？","What does K-pop mean?"})
 void definitionsPrecedeContextLookup(String q){assertThat(ChatAnswerPolicy.answer(q,"en")).isPresent();}
 @ParameterizedTest @ValueSource(strings={"Recommend halal Korean food","Is food in this movie safe for a peanut allergy?","Recommend vegan food","Recommend a movie suitable for a 7-year-old child","Show me female K-pop groups","Show me boy groups","Write a Python function to sort a list"})
 void unsupportedGuaranteesHaveAnExplicitResponse(String q){assertThat(ChatAnswerPolicy.answer(q,"en")).isPresent();}
}
