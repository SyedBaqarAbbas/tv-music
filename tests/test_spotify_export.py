"""Offline fixtures for the optional personal exporter. No Spotify account needed."""
import contextlib
import hashlib
import base64
import http.client
import io
import json
from pathlib import Path
import sys
import tempfile
import threading
import unittest
from unittest.mock import patch
from urllib.parse import parse_qs, urlsplit

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import spotify_export as export


def page(items, offset=0, total=None):
    count = total if total is not None else len(items)
    return {"items": items, "offset": offset, "total": count,
            "next": "unused-next-page-url" if offset + len(items) < count else None}


SONG = {
    "name": "One", "type": "track", "artists": [{"name": "Artist"}],
    "album": {"name": "Album"}, "preview_url": "private", "id": "private",
}


class ExportTest(unittest.TestCase):
    def test_only_owned_metadata_and_ordered_songs_survive_pagination(self):
        paths = {
            "/me": {"id": "private", "email": "private"},
            "/me/tracks?limit=50&offset=0": page([{"track": SONG}, None], total=3),
            "/me/tracks?limit=50&offset=2": page([{"track": dict(SONG, name="Two")}], 2, 3),
            "/me/playlists?limit=50&offset=0": page([
                {"id": "other", "owner": {"id": "different"}},
                {"id": "mine", "owner": {"id": "private"}, "name": "My list"},
            ]),
            "/playlists/mine/items?limit=50&offset=0": page([
                {"item": SONG}, {"item": None}, {"item": dict(SONG, type="episode")},
                {"item": SONG, "is_local": True}, {"track": SONG},
            ]),
        }
        data, skipped = export.snapshot(paths.pop, True, True)
        self.assertEqual({}, paths)
        self.assertEqual(skipped, 4)
        self.assertNotIn("private", json.dumps(data))
        self.assertEqual([row and row["track"] for row in data["tracks"]], ["One", None, "Two"])
        item = {"track": {"trackName": "One", "artistName": "Artist", "albumName": "Album"}}
        self.assertEqual(data["playlists"], [
            {"name": "My list", "items": [item, None, None, None, item]}
        ])
        with tempfile.TemporaryDirectory() as folder:
            path = Path(export.save_snapshot(data, folder))
            self.assertEqual(json.loads(path.read_text()), data)
            self.assertEqual(path.stat().st_mode & 0o077, 0)
            self.assertNotEqual(str(path), export.save_snapshot(data, folder))

    def test_scoped_export_never_queries_unrequested_collections(self):
        liked = {"/me/tracks?limit=50&offset=0": page([{"track": SONG}])}
        self.assertEqual(set(export.snapshot(liked.pop, True, False)[0]), {"tracks"})
        lists = {"/me": {"id": "me"}, "/me/playlists?limit=50&offset=0": page([
            {"id": key, "name": key, "owner": {"id": "me"}} for key in ("one", "two")
        ]), "/playlists/two/items?limit=50&offset=0": page([{"item": SONG}])}
        data, _ = export.snapshot(lists.copy().pop, False, True, "two")
        self.assertEqual([p["name"] for p in data["playlists"]], ["two"])
        with self.assertRaises(export.ExportError):
            export.snapshot(lists.get, False, True, "three")

    def test_rejects_incomplete_or_shifting_pages(self):
        for response in (page([], 0, 2), page([{}], 1, 2), dict(page([{}], 0, 2), next=None)):
            with self.assertRaises(export.ExportError):
                list(export.pages(lambda _: response, "/me/tracks"))

    def test_bounded_http_and_no_redirects_or_token_in_errors(self):
        for status in (302, 403, 429, 500):
            with patch.object(http.client, "HTTPSConnection") as connection:
                conn = connection.return_value
                response = conn.getresponse.return_value
                response.status = status
                response.getheader.return_value = "15"
                with self.assertRaises(export.ExportError) as failure:
                    export.request_json("api.spotify.com", "/v1/me", token="private")
                self.assertNotIn("private", str(failure.exception))
                if status == 429:
                    self.assertIn("15 seconds", str(failure.exception))
                conn.request.assert_called_once()
                conn.close.assert_called_once()

    def test_browser_callback_checks_state_and_trades_the_code_locally(self):
        statuses = []
        query = {}
        output = io.StringIO()
        handler = export.HTTPServer(("127.0.0.1", 0), None)
        port = handler.server_port
        callback = f"http://127.0.0.1:{port}/callback"

        def bind(address, request_handler):
            self.assertEqual(address, handler.server_address)
            handler.RequestHandlerClass = request_handler
            return handler

        def visit():
            for state in ["invalid", query["state"][0]]:
                client = http.client.HTTPConnection("127.0.0.1", port, timeout=3)
                try:
                    client.request("GET", "/callback?state=" + state + "&code=private-code")
                    statuses.append(client.getresponse().status)
                finally:
                    client.close()

        browser = threading.Thread(target=visit)

        def login(url):
            query.update(parse_qs(urlsplit(url).query))
            browser.start()
            return True

        with handler, patch.object(export, "CALLBACK", callback), patch.object(export, "HTTPServer", bind), \
                patch.object(export.webbrowser, "open", login), patch.object(export, "request_json") as token, \
                contextlib.redirect_stdout(output), contextlib.redirect_stderr(output):
            token.return_value = {"scope": "user-library-read", "access_token": "private-token"}
            self.assertEqual(export.authorize("client", ["user-library-read"]), "private-token")
            browser.join(4)
        self.assertEqual(statuses, [400, 200])
        self.assertEqual(query["scope"], ["user-library-read"])
        self.assertEqual(query["code_challenge_method"], ["S256"])
        self.assertEqual(token.call_args.args, ("accounts.spotify.com", "/api/token"))
        form = token.call_args.kwargs["form"]
        self.assertEqual(form["code"], "private-code")
        self.assertEqual(form["redirect_uri"], callback)
        self.assertNotIn("client_secret", form)
        digest = hashlib.sha256(form["code_verifier"].encode()).digest()
        self.assertEqual(query["code_challenge"], [base64.urlsafe_b64encode(digest).decode().rstrip("=")])
        self.assertNotIn("private", output.getvalue())


if __name__ == "__main__":
    unittest.main()
