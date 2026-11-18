package com.init.kwave.chat;

import com.init.kwave.chat.dto.ChatTurnRequest;
import com.init.kwave.chat.service.ChatQueryPolicy;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

class ChatQueryPolicyTest {
    @Test void multilingualLocationAndCurrentQuestionsRequireSearch() {
        for (String question : List.of("this movie's places", "Where was it filmed?", "latest album", "촬영지를 알려줘", "ロケ地は？", "拍摄地在哪里"))
            assertThat(ChatQueryPolicy.requiresWeb(question, List.of())).as(question).isTrue();
        assertThat(ChatQueryPolicy.requiresWeb("Why do Koreans use honorifics?", List.of())).isFalse();
    }

    @Test void followUpRetainsNeedForVerification() {
        assertThat(ChatQueryPolicy.requiresWeb("Tell me more about it", List.of(new ChatTurnRequest("user", "Where was it filmed?")))).isTrue();
        assertThat(ChatQueryPolicy.requiresWeb("Explain kimchi", List.of(new ChatTurnRequest("user", "Where was it filmed?")))).isFalse();
        assertThat(ChatQueryPolicy.requiresWeb("recommend something like that", List.of(new ChatTurnRequest("user", "Where was it filmed?")))).isFalse();
    }
}
