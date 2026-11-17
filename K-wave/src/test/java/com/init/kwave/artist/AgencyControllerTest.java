package com.init.kwave.artist;

import com.init.kwave.artist.controller.ArtistV1Controller;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AgencyControllerTest {

    private final ArtistService artistService = mock(ArtistService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ArtistV1Controller(artistService))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void agency_는_앞뒤_공백을_떼고_넘기고_100자를_넘으면_거절한다() throws Exception {
        when(artistService.getArtists(any(Pageable.class), isNull(), eq("HYBE"), eq("en")))
                .thenReturn(Page.empty(PageRequest.of(0, 20)));

        mvc.perform(get("/api/v1/artists").param("agency", " HYBE ")).andExpect(status().isOk());
        verify(artistService).getArtists(any(Pageable.class), isNull(), eq("HYBE"), eq("en"));

        mvc.perform(get("/api/v1/artists").param("agency", "a".repeat(101))).andExpect(status().isBadRequest());
    }

    @Test
    void 같은_소속사_limit_는_50_으로_맞추고_1_미만은_거절한다() throws Exception {
        mvc.perform(get("/api/v1/artists/7/same-agency")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/artists/7/same-agency").param("limit", "100").param("lang", "KO"))
                .andExpect(status().isOk());

        verify(artistService).getSameAgencyArtists(7, 10, "en");
        verify(artistService).getSameAgencyArtists(7, 50, "ko");
        mvc.perform(get("/api/v1/artists/7/same-agency").param("limit", "0")).andExpect(status().isBadRequest());
    }

    @Test
    void 필터_메타데이터에_agency_를_알린다() throws Exception {
        mvc.perform(get("/api/v1/artists/filters")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.agency").value(true));
    }
}
