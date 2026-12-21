import importlib.util
import pathlib
import unittest

spec = importlib.util.spec_from_file_location("filming", pathlib.Path(__file__).with_name("build_filming_locations.py"))
filming = importlib.util.module_from_spec(spec)
spec.loader.exec_module(filming)


def drama(place_name, region, place_name_en="", address="", tourist_id="", image="", lat="", lng="",
          title="드라마", tmdb_id="1", scene="장면"):
    return {"tmdb_id": tmdb_id, "video_title": title, "place_name": place_name, "place_name_en": place_name_en,
            "region": region, "scene": scene, "tourist_content_id": tourist_id, "address": address,
            "lat": lat, "lng": lng, "image": image}


def movie(place_name, sido, place_name_en="", image="", lat="37.1", lng="127.1", scene="장면"):
    return {"tmdb_id": "9", "video_title": "영화", "place_name": place_name, "place_name_en": place_name_en,
            "sido": sido, "address": "", "scene": scene, "lat": lat, "lng": lng, "image": image}


class RegionTests(unittest.TestCase):
    def test_messy_region_texts_become_one_province(self):
        cases = {"Seoul": "서울", "서울 종로구": "서울", "서울특별시": "서울", "Gyeonggi-do (Suwon)": "경기",
                 "Pohang": "경북", "Jeonju": "전북", "Jeju Island": "제주", "Chungcheongbuk-do": "충북",
                 "Seoul/Gyeonggi-do": "서울", "광주광역시 북구": "광주", "강원도": "강원", "": None}
        for text, expected in cases.items():
            self.assertEqual(filming.region_of(text), expected, text)

    def test_tourism_address_for_gwangju_counts_as_both(self):
        self.assertEqual(filming.address_regions("110 Haseo-ro, Buk-gu, Jeonnam-Gwangju Special Metropolitan City"),
                         {"광주", "전남"})
        self.assertEqual(filming.address_regions("2 Girin-daero, Wansan-gu, Jeonju-si, Jeonbuk-do"), {"전북"})


class BuildTests(unittest.TestCase):
    def test_tourist_match_in_another_province_loses_photo_and_coordinates(self):
        rows, dropped = filming.build([], [drama(
            "남산공원", "Seoul", "Goseong Namsan Park (남산공원(고성))",
            "Sunam-ri, Goseong-eup, Goseong-gun, Gyeongsangnam-do", "4198976",
            "https://tong.visitkorea.or.kr/a.jpg", "34.96", "128.32")])
        row = rows[0]
        self.assertEqual(row["region"], "서울")
        self.assertEqual((row["image_url"], row["latitude"], row["place_name_en"]), ("", "", ""))
        self.assertIn("query=%EB%82%A8%EC%82%B0%EA%B3%B5%EC%9B%90%20Seoul", row["map_url"])
        self.assertEqual(dropped, ["드라마 남산공원 (서울≠경남)"])

    def test_university_matched_to_its_hospital_is_dropped(self):
        rows, dropped = filming.build([], [drama(
            "조선대학교", "Gwangju", "Chosun University Hospital (조선대학교병원)",
            "365 Pilmun-daero, Dong-gu, Jeonnam-Gwangju Special Metropolitan City", "1", "https://x/1.jpg",
            "35.1", "126.9")])
        self.assertEqual(rows[0]["image_url"], "")
        self.assertIn("병원", dropped[0])

    def test_matching_tourist_place_keeps_photo_with_https_and_clean_english_name(self):
        rows, dropped = filming.build([], [drama(
            "전주한옥마을", "Jeonju", "Jeonju Hanok Village [Slow City] (전북 전주 한옥마을 [슬로시티])",
            "99 Girin-daero, Wansan-gu, Jeonju-si, Jeonbuk-do", "264285",
            "http://tong.visitkorea.or.kr/b.jpg", "35.81", "127.15")])
        row = rows[0]
        self.assertEqual(dropped, [])
        self.assertEqual(row["place_name_en"], "Jeonju Hanok Village")
        self.assertEqual(row["image_url"], "https://tong.visitkorea.or.kr/b.jpg")
        self.assertEqual(row["map_url"], "https://www.google.com/maps/search/?api=1&query=35.81%2C127.15")

    def test_movie_rows_come_first_and_scene_loses_trailing_comma(self):
        rows, _ = filming.build([movie("부남해변", "강원도", "Bunam Beach (부남해변)", scene="해변암석 엔딩장면,")],
                                [drama("한미서점", "Incheon")])
        self.assertEqual([r["place_name"] for r in rows], ["부남해변", "한미서점"])
        self.assertEqual(rows[0]["scene"], "해변암석 엔딩장면")
        self.assertEqual(rows[0]["region"], "강원")

    def test_region_falls_back_to_place_name_and_same_place_twice_in_one_work_is_kept_once(self):
        rows, _ = filming.build([], [drama("서울 성북구 장위동", ""), drama("서울 성북구 장위동", "Seoul"),
                                     drama("서울 성북구 장위동", "Seoul", tmdb_id="2")])
        self.assertEqual([(r["tmdb_id"], r["region"]) for r in rows], [("1", "서울"), ("2", "서울")])

    def test_row_without_place_name_is_left_out(self):
        rows, _ = filming.build([], [drama("", "Seoul"), drama(" ", "Seoul"), drama("한미서점", "Incheon")])
        self.assertEqual([r["place_name"] for r in rows], ["한미서점"])


if __name__ == "__main__":
    unittest.main()
