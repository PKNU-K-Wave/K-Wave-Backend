import csv
import importlib.util
import pathlib
import tempfile
import unittest

spec = importlib.util.spec_from_file_location("similar", pathlib.Path(__file__).with_name("build_video_similar.py"))
similar = importlib.util.module_from_spec(spec)
spec.loader.exec_module(similar)


def write(path, header, rows):
    with open(path, "w", encoding="utf-8-sig", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(header)
        writer.writerows(rows)


class VideoSimilarTests(unittest.TestCase):
    def test_text_has_genres_story_and_background_but_not_title(self):
        works = None
        with tempfile.TemporaryDirectory() as folder:
            video = pathlib.Path(folder) / "K-Video"
            video.mkdir()
            write(video / "k_video_base.csv", ["ID", "대분류", "세부유형", "제목", "장르", "개요"],
                  [["94796", "TV", "드라마", "사랑의 불시착", "드라마, 코미디", "북한에 불시착한 재벌 딸"],
                   ["496243", "영화", "영화", "기생충", "코미디, 스릴러", ""]])
            write(video / "k_video_background.csv", ["작품_ID", "제목", "유형", "한국적_배경_설명"],
                  [["94796", "사랑의 불시착", "드라마", "분단"]])
            works = similar.read_works(folder)
        self.assertEqual([(w["id"], w["type"]) for w in works], [("94796", "drama"), ("496243", "movie")])
        self.assertEqual(works[0]["text"], "장르: 드라마, 코미디\n줄거리: 북한에 불시착한 재벌 딸\n한국적 배경: 분단")
        self.assertNotIn("사랑의 불시착", works[0]["text"])
        # 빈 칸은 줄을 만들지 않는다
        self.assertEqual(works[1]["text"], "장르: 코미디, 스릴러")

    def test_neighbors_rank_dramas_and_movies_separately_without_self(self):
        works = [{"id": "1", "type": "drama"}, {"id": "2", "type": "drama"}, {"id": "3", "type": "drama"},
                 {"id": "4", "type": "movie"}, {"id": "5", "type": "movie"}]
        vectors = [[1, 0], [0.9, 0.1], [0, 1], [0.8, 0.2], [0.1, 0.9]]

        rows = similar.neighbors(works, vectors, top=1)

        of_first = [(works[j]["id"], rank) for i, j, rank, _ in rows if i == 0]
        self.assertEqual(of_first, [("2", 1), ("4", 1)])
        self.assertTrue(all(i != j for i, j, _, _ in rows))
        self.assertEqual(len(rows), len(works) * 2)

    def test_hash_changes_when_text_changes(self):
        self.assertNotEqual(similar.text_hash("a"), similar.text_hash("b"))
        self.assertEqual(similar.text_hash("a"), similar.text_hash("a"))

    def test_csv_has_ids_titles_rank_and_score(self):
        works = [{"id": "1", "type": "drama", "title": "A"}, {"id": "2", "type": "movie", "title": "B"}]
        with tempfile.TemporaryDirectory() as folder:
            out = pathlib.Path(folder) / "out.csv"
            similar.write_csv(out, works, [(0, 1, 1, 0.123456)])
            with open(out, encoding="utf-8-sig", newline="") as f:
                rows = list(csv.DictReader(f))
        self.assertEqual(rows, [{"tmdb_id": "1", "video_type": "drama", "video_title": "A", "similar_tmdb_id": "2",
                                 "similar_video_type": "movie", "similar_video_title": "B", "rank": "1", "score": "0.1235"}])


if __name__ == "__main__":
    unittest.main()
