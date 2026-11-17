package com.init.kwave.artist;

import com.init.kwave.artist.service.AgencyGroups;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AgencyGroupsTest {

    @Test
    void HYBE_계열은_표기가_섞여도_모두_HYBE_로_묶인다() {
        assertThat(AgencyGroups.labelsOf("HYBE")).hasValueSatisfying(labels -> assertThat(labels).hasSize(8)
                .contains("쏘스뮤직", "쏘스뮤직(HYBE)", "빌리프랩(HYBE)", "BELIFT LAB(HYBE)", "ADOR"));
        assertThat(AgencyGroups.groupOf("ADOR")).contains("HYBE");
        assertThat(AgencyGroups.groupOf(" 빅히트뮤직(HYBE) ")).contains("HYBE");
    }

    @Test
    void 그룹사에_안_묶인_소속사는_원본_표기를_그대로_보여_준다() {
        assertThat(AgencyGroups.groupOf("JYP엔터테인먼트")).isEmpty();
        assertThat(AgencyGroups.labelsOf("JYP엔터테인먼트")).isEmpty();
        assertThat(AgencyGroups.displayGroup("빌리프랩(HYBE)")).isEqualTo("HYBE");
        assertThat(AgencyGroups.displayGroup(" JYP엔터테인먼트 ")).isEqualTo("JYP엔터테인먼트");
        assertThat(AgencyGroups.displayGroup(" ")).isNull();
        assertThat(AgencyGroups.displayGroup(null)).isNull();
    }
}
