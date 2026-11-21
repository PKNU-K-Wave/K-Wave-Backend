import argparse
import importlib.util
import json
import pathlib
import tempfile
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("builder", pathlib.Path(__file__).with_name("build_chat_index.py"))
builder = importlib.util.module_from_spec(spec)
spec.loader.exec_module(builder)


class IndexTests(unittest.TestCase):
    def test_ids_types_and_tags_are_not_conflated(self):
        doc = builder.document("songs", {"songId": 7, "contentId": 101, "title": "Song", "genreMain": "Ballad", "moodMain": "calm"}, "ja")
        self.assertEqual((doc["kind"], doc["domainId"], doc["contentId"], doc["genres"]), ("song", 7, 101, ["Ballad"]))
        self.assertEqual(builder.document("videos", {"contentId": 1, "type": "MOVIE", "title": "Film", "description": "a<br>b", "genreCodes": ["ROMANCE"]}, "en")["genres"], ["ROMANCE"])

    def test_vector_validation(self):
        self.assertEqual(builder.normalized([3, 4]), [0.6, 0.8])
        for value in ([0, 0], [float("nan"), 1], [float("inf")], []):
            with self.assertRaises(ValueError):
                builder.normalized(value)

    def test_atomic_failure_keeps_previous_index(self):
        with tempfile.TemporaryDirectory() as folder:
            output = pathlib.Path(folder) / "index.jsonl"
            output.write_text("previous", encoding="utf-8")
            args = argparse.Namespace(api="https://example.org", model="test", port=11434, languages=["en"], output=str(output))
            rows = [{"contentId": 1, "type": "MOVIE", "title": "Film"}]
            with patch.object(builder, "catalog_pages", return_value=iter([rows])), patch.object(builder, "read_json", return_value={"model": "wrong", "embeddings": [[1, 0]]}):
                with self.assertRaises(ValueError):
                    builder.build(args)
            self.assertEqual(output.read_text(encoding="utf-8"), "previous")
            self.assertEqual(len(list(pathlib.Path(folder).iterdir())), 1)

    def test_atomic_success_preserves_model_header_and_document_schema(self):
        with tempfile.TemporaryDirectory() as folder:
            output = pathlib.Path(folder) / "index.jsonl"
            args = argparse.Namespace(api="https://example.org", model="test", port=11434, languages=["en"], output=str(output))
            def pages(base, collection, lang):
                row = {"contentId": {"videos": 1, "songs": 2, "artists": 3}[collection], "type": "MOVIE", "title": "Title", "name": "Name", "songId": 4, "artistId": 5}
                return iter([[row]])
            with patch.object(builder, "catalog_pages", side_effect=pages), patch.object(builder, "read_json", return_value={"model": "test", "embeddings": [[1, 0]]}):
                builder.build(args)
            records = [json.loads(line) for line in output.read_text(encoding="utf-8").splitlines()]
            self.assertEqual(records[0]["model"], "test")
            self.assertEqual([d["kind"] for d in records[1:]], ["movie", "song", "idol"])


if __name__ == "__main__":
    unittest.main()

