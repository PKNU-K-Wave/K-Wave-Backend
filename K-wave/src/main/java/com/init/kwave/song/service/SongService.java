package com.init.kwave.song.service;

import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SongService {

    private final SongRepository songRepository;

    /** 곡 목록을 페이지 단위로 조회한다 **/
    public Page<SongResponse> getSongs(Pageable pageable) {
        return songRepository.findAll(pageable)
                .map(SongResponse::from);
    }

    /** 노래 상세 조회 **/
    public SongResponse getSong(Integer songId) {

        Song song = songRepository.findById(songId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 노래입니다."));

        return SongResponse.from(song);
    }
}
