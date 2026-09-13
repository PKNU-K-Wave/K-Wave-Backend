package com.init.kwave.chat;

import com.init.kwave.chat.controller.ChatController;
import com.init.kwave.chat.dto.ChatResponse;
import com.init.kwave.chat.service.ChatService;
import com.init.kwave.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ChatControllerTest {
    @Test void returnsFrontendResponseEnvelope() throws Exception {
        var service = mock(ChatService.class);
        when(service.chat(any())).thenReturn(new ChatResponse("Catalog answer", List.of(), "catalog"));
        var mvc = MockMvcBuilders.standaloneSetup(new ChatController(service)).build();
        mvc.perform(post("/api/v1/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"aespa\",\"language\":\"en\",\"history\":[]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.responseMode").value("catalog"))
                .andExpect(jsonPath("$.data.answer").value("Catalog answer"));
    }
    @Test void invalidMessageReturns400() throws Exception {
        var service = mock(ChatService.class);
        when(service.chat(any())).thenThrow(new IllegalArgumentException("Message is required"));
        var mvc = MockMvcBuilders.standaloneSetup(new ChatController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        mvc.perform(post("/api/v1/chat").contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"\"}"))
                .andExpect(status().isBadRequest());
    }
}
