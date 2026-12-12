package com.init.kwave.artist.service;

import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.artist.dto.MemberResponse;
import com.init.kwave.artist.dto.SoloGroupResponse;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.entity.ArtistTranslation;
import com.init.kwave.artist.entity.Member;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.artist.repository.ArtistSpecifications;
import com.init.kwave.artist.repository.ArtistTranslationRepository;
import com.init.kwave.artist.repository.MemberRepository;
import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArtistService {

    private final ArtistRepository artistRepository;
    private final MemberRepository memberRepository;
    private final SongRepository songRepository;
    private final ArtistTranslationRepository artistTranslationRepository;
    private final TranslatedTitleLoader translatedTitleLoader;

    public List<String> getGenerations() {
        return artistRepository.findGenerations();
    }

    /** 아티스트 목록을 페이지 단위로 조회한다 (이름·소개·팬덤은 요청 언어, 번역이 없으면 한국어) **/
    public Page<ArtistResponse> getArtists(Pageable pageable, String language) {
        return getArtists(pageable, null, language);
    }

    public Page<ArtistResponse> getArtists(Pageable pageable, String generation, String language) {
        return getArtists(pageable, generation, null, language);
    }

    /** generation·agency 로 거른 아티스트 목록. agency 가 그룹사 이름(HYBE)이면 계열 레이블 전체, 아니면 원본 표기와 일치 **/
    public Page<ArtistResponse> getArtists(Pageable pageable, String generation, String agency, String language) {
        Specification<Artist> spec = ArtistSpecifications.all();
        if (generation != null) spec = spec.and(ArtistSpecifications.hasGeneration(generation));
        if (agency != null) spec = spec.and(ArtistSpecifications.hasAgencyIn(AgencyGroups.labelsOf(agency).orElse(Set.of(agency))));
        // 인기순은 청취자 수가 없는 아티스트를 뒤로 보내야 해서 정렬을 Specification 이 직접 붙인다
        Sort.Order popularity = pageable.getSort().getOrderFor("lastfmListeners");
        if (popularity != null) {
            spec = spec.and(ArtistSpecifications.orderByPopularity(popularity.isAscending()));
            pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        }
        return toResponses(artistRepository.findAll(spec, pageable), language);
    }

    /** 그해 데뷔한 아티스트를 Last.fm 청취자 순으로 limit 팀까지 조회한다 **/
    public List<ArtistResponse> getDebutArtists(int year, int limit, String language) {
        Specification<Artist> spec = ArtistSpecifications.debutedIn(year)
                .and(ArtistSpecifications.orderByPopularity(false));
        return toResponses(artistRepository.findAll(spec, PageRequest.of(0, limit)), language).getContent();
    }

    /** 세대의 아티스트를 청취자 순으로 limit 팀까지 조회한다. totalElements 가 그 세대 아티스트 수 **/
    public Page<ArtistResponse> getPopularArtistsOfGeneration(String generation, int limit, String language) {
        Specification<Artist> spec = ArtistSpecifications.hasGeneration(generation)
                .and(ArtistSpecifications.orderByPopularity(false));
        return toResponses(artistRepository.findAll(spec, PageRequest.of(0, limit)), language);
    }

    /**
     * 같은 소속사 아티스트를 limit 팀까지 조회한다 (본인 제외).
     * 같은 레이블을 먼저 청취자 순으로 채우고, 그룹사(HYBE)에 묶인 레이블이면 남은 자리를 계열 다른 레이블로 채운다.
     * 소속사 정보가 없으면 빈 목록
     **/
    public List<ArtistResponse> getSameAgencyArtists(Integer artistId, int limit, String language) {
        Artist artist = artistRepository.findById(artistId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 아티스트입니다."));
        if (artist.getAgency() == null || artist.getAgency().isBlank()) {
            return List.of();
        }
        String label = artist.getAgency().trim();
        List<Artist> result = new ArrayList<>(findPopularByAgencies(Set.of(label), artistId, limit));

        Set<String> otherLabels = AgencyGroups.groupOf(label).flatMap(AgencyGroups::labelsOf).orElse(Set.of()).stream()
                .filter(other -> !other.equals(label))
                .collect(Collectors.toSet());
        if (result.size() < limit && !otherLabels.isEmpty()) {
            result.addAll(findPopularByAgencies(otherLabels, artistId, limit - result.size()));
        }
        return toResponses(new PageImpl<>(result), language).getContent();
    }

    private List<Artist> findPopularByAgencies(Set<String> agencies, Integer excludedArtistId, int limit) {
        Specification<Artist> spec = ArtistSpecifications.hasAgencyIn(agencies)
                .and(ArtistSpecifications.notArtist(excludedArtistId))
                .and(ArtistSpecifications.orderByPopularity(false));
        return artistRepository.findAll(spec, PageRequest.of(0, limit)).getContent();
    }

    // 이름 번역과 소개·팬덤 번역을 한 번에 모아 응답으로 바꾼다
    private Page<ArtistResponse> toResponses(Page<Artist> artists, String language) {
        Map<Integer, String> names = translatedTitleLoader.titles(
                artists.getContent().stream().map(a -> a.getContent().getContentId()).toList(), language);
        Map<Integer, ArtistTranslation> translations = loadTranslations(
                artists.getContent().stream().map(Artist::getArtistId).toList(), language);
        return artists.map(artist -> ArtistResponse.from(artist,
                names.get(artist.getContent().getContentId()), translations.get(artist.getArtistId()), language));
    }

    /** 아티스트 상세 조회 **/
    public ArtistResponse getArtist(Integer artistId, String language) {

        Artist artist = artistRepository.findById(artistId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 아티스트입니다."));

        Integer contentId = artist.getContent().getContentId();
        String name = translatedTitleLoader.titles(List.of(contentId), language).get(contentId);
        return ArtistResponse.from(artist, name, loadTranslations(List.of(artistId), language).get(artistId), language);
    }

    /** 아티스트의 멤버 목록을 그룹 안 순서대로 조회한다. 솔로 아티스트는 빈 목록, includeFormer 가 false 면 현재 멤버만 **/
    public List<MemberResponse> getMembers(Integer artistId, String language, boolean includeFormer) {
        Artist artist = artistRepository.findById(artistId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 아티스트입니다."));
        if (!Boolean.TRUE.equals(artist.getIsGroup())) {
            return List.of();
        }
        return memberRepository.findByArtistArtistIdOrderByMemberOrderAscMemberIdAsc(artistId).stream()
                .filter(member -> includeFormer || !Boolean.TRUE.equals(member.getIsFormer()))
                .map(member -> MemberResponse.from(member, language))
                .toList();
    }

    /** 솔로 아티스트의 원래 그룹 목록 (멤버 CSV 의 solo_artist_id 로 이어진 그룹). 이어진 그룹이 없으면 빈 목록 **/
    public List<SoloGroupResponse> getSoloGroups(Integer artistId, String language) {
        if (!artistRepository.existsById(artistId)) {
            throw new EntityNotFoundException("존재하지 않는 아티스트입니다.");
        }
        List<Member> members = memberRepository.findBySoloArtistArtistIdOrderByMemberIdAsc(artistId);
        List<Integer> contentIds = members.stream().map(m -> m.getArtist().getContent().getContentId()).distinct().toList();
        Map<Integer, String> names = contentIds.isEmpty() ? Map.of() : translatedTitleLoader.titles(contentIds, language);
        return members.stream()
                .map(m -> SoloGroupResponse.from(m, names.get(m.getArtist().getContent().getContentId()), language))
                .toList();
    }

    /** 특정 아티스트의 대표곡 목록 조회 **/
    public List<SongResponse> getSongs(Integer artistId, String language) {
        List<Song> songs = songRepository.findByArtistArtistId(artistId);
        Map<Integer, String> titles = translatedTitleLoader.titles(SongResponse.titleContentIds(songs), language);
        return songs.stream()
                .map(song -> SongResponse.from(song, titles, language))
                .toList();
    }

    // 요청 언어의 소개·팬덤 번역을 artistId 별로 모은다. 한국어 요청이면 원문을 쓰므로 비어 있다
    private Map<Integer, ArtistTranslation> loadTranslations(List<Integer> artistIds, String language) {
        if (artistIds.isEmpty() || SupportedLanguage.KOREAN.equals(language)) {
            return Map.of();
        }
        return artistTranslationRepository.findByArtistIdInAndLanguage(artistIds, language).stream()
                .collect(Collectors.toMap(ArtistTranslation::getArtistId, Function.identity()));
    }
}
