package com.init.kwave.chat;

import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.chat.client.OpenAiChatClient;
import com.init.kwave.chat.dto.ChatRequest;
import com.init.kwave.chat.service.ChatService;
import com.init.kwave.recommendation.service.RecommendationService;
import com.init.kwave.search.dto.SearchResultResponse;
import com.init.kwave.search.service.SearchService;
import com.init.kwave.song.service.SongService;
import com.init.kwave.video.service.VideoService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {
    @Mock SearchService searchService;
    @Mock RecommendationService recommendations;
    @Mock VideoService videos;
    @Mock ArtistService artists;
    @Mock SongService songs;
    @Mock OpenAiChatClient llm;
    @InjectMocks ChatService service;

    @Test void rejectsEmptyMessageBeforeDatabaseOrLlm() {
        assertThatThrownBy(() -> service.chat(new ChatRequest(" ", "en", null, List.of()))).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(searchService, llm);
    }
    @Test void returnsDatabaseTitleAndCorrectDomainIdWithoutLlm() {
        when(searchService.search(eq("aespa"), eq("en"), isNull(), any())).thenReturn(new PageImpl<>(List.of(new SearchResultResponse("ARTIST", null, 21, 201, "aespa", "MY", "image"))));
        var response = service.chat(new ChatRequest("aespa", "en", null, List.of()));
        assertThat(response.responseMode()).isEqualTo("catalog");
        assertThat(response.suggestions()).hasSize(1);
        assertThat(response.suggestions().get(0).id()).isEqualTo("artist-21");
        assertThat(response.suggestions().get(0).contentId()).isEqualTo(201);
    }
    @Test void romanceQuestionPassesGenreAndDoesNotInventResults() {
        when(searchService.search(anyString(), eq("en"), isNull(), any())).thenReturn(Page.empty());
        var response = service.chat(new ChatRequest("recommend romance drama", "en", null, List.of()));
        verify(recommendations).recommend(eq(List.of("drama")), eq(List.of("Romance")), eq(6));
        assertThat(response.suggestions()).isEmpty();
        assertThat(response.answer()).contains("No matching");
    }
    @Test void usesLlmAnswerWithDatabaseEvidence() {
        when(searchService.search(anyString(), eq("ja"), isNull(), any())).thenReturn(Page.empty());
        when(llm.answer(eq("ja"), any())).thenReturn(Optional.of("回答"));
        assertThat(service.chat(new ChatRequest("test", "ja", null, List.of())).responseMode()).isEqualTo("llm");
    }
}
