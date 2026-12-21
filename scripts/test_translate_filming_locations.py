import importlib.util
import pathlib
import unittest

spec = importlib.util.spec_from_file_location(
    "translate_filming", pathlib.Path(__file__).with_name("translate_filming_locations.py"))
translate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(translate)

PLACE = {"tmdb_id": "129888", "video_title": "스물다섯 스물하나", "place_name": "한벽터널",
         "place_name_en": "Hanbyeok Tunnel", "region": "전북", "scene": "나희도와 백이진이 이별하는 터널"}
ITEM = {"id": "129888:한벽터널", "name_en": "Hanbyeok Tunnel", "name_ja": "寒碧トンネル", "name_zh": "寒碧隧道",
        "scene_en": "The tunnel where Hee-do and Yi-jin part", "scene_ja": "ヒドとイジンが別れるトンネル",
        "scene_zh": "希度和伊珍分别的隧道"}


class ToRowsTests(unittest.TestCase):
    def test_each_language_gets_name_scene_and_region_from_the_fixed_table(self):
        rejected = []
        rows = translate.to_rows([PLACE], [ITEM], set(), rejected)
        self.assertEqual(rejected, [])
        self.assertEqual(rows[0], ["129888", "한벽터널", "en", "Hanbyeok Tunnel", "Jeonbuk-do",
                                   "The tunnel where Hee-do and Yi-jin part", "machine"])
        self.assertEqual([(r[2], r[4]) for r in rows], [("en", "Jeonbuk-do"), ("ja", "全羅北道"), ("zh", "全罗北道")])

    def test_language_with_leftover_hangul_or_missing_scene_is_not_saved(self):
        rejected = []
        rows = translate.to_rows([PLACE], [{**ITEM, "name_ja": "한벽トンネル", "scene_zh": ""}], set(), rejected)
        self.assertEqual([r[2] for r in rows], ["en"])
        self.assertEqual(rejected, ["129888:한벽터널 ja", "129888:한벽터널 zh"])

    def test_already_saved_language_and_missing_reply_are_skipped(self):
        rejected = []
        rows = translate.to_rows([PLACE], [ITEM], {("129888", "한벽터널", "en")}, rejected)
        self.assertEqual([r[2] for r in rows], ["ja", "zh"])
        self.assertEqual(translate.to_rows([PLACE], [], set(), rejected), [])
        self.assertEqual(rejected, ["129888:한벽터널 응답 없음"])

    def test_place_without_scene_keeps_name_only(self):
        rows = translate.to_rows([{**PLACE, "scene": ""}], [{**ITEM, "scene_en": "x"}], set(), [])
        self.assertEqual([r[5] for r in rows], ["", "", ""])


if __name__ == "__main__":
    unittest.main()
