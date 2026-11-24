package com.init.kwave.chat;

import com.init.kwave.chat.service.CatalogIntent;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ChatBrowsingIntentTest {
    @Test void genericBrowsingIsNotATitleSearch() {
        for(String message:new String[]{"Show me K-POP groups", "What should I watch first?",
                "What can I watch tonight?", "What should I listen to next?", "Show me popular Korean dramas",
                "Can you show me some K-pop groups?", "Find me some solo artists", "Show me songs"}) {
            var intent=CatalogIntent.parse(message);
            assertThat(intent.kind()).as(message).isEqualTo(CatalogIntent.Kind.RECOMMEND);
            assertThat(intent.query()).as(message).isEmpty();
            assertThat(intent.domain()).as(message).isNotNull();
        }
        assertThat(CatalogIntent.parse("Show me K-POP groups").groupsOnly()).isTrue();
        assertThat(CatalogIntent.parse("What should I watch first?").domain()).isEqualTo("video");
        assertThat(CatalogIntent.parse("What should I listen to next?").domain()).isEqualTo("song");
        assertThat(CatalogIntent.parse("recommend dramas to watch").videoType()).isEqualTo("DRAMA");
        assertThat(CatalogIntent.parse("recommend movies and dramas to watch").videoType()).isNull();
    }
    @Test void explicitSubjectsAndConstraintsRemainIntact() {
        assertThat(CatalogIntent.parse("Who are BTS members?").query()).isEqualTo("BTS");
        assertThat(CatalogIntent.parse("recommend movies like Parasite").query()).isEqualTo("Parasite");
        assertThat(CatalogIntent.parse("recommend a romance movie without horror").genres()).contains("ROMANCE");
        assertThat(CatalogIntent.parse("recommend a romance movie without horror").excludedGenres()).contains("HORROR");
        assertThat(CatalogIntent.parse("recommend 4th generation groups").generation()).isEqualTo("4세대");
        assertThat(CatalogIntent.parse("recommend calm music").mood()).isEqualTo("calm");
    }
}

