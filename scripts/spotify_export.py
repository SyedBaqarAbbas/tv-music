#!/usr/bin/env python3
"""Take a private, read-only snapshot of your Spotify library metadata."""

import argparse
import base64
import hashlib
import http.client
from http.server import BaseHTTPRequestHandler, HTTPServer
import json
import os
from pathlib import Path
import re
import secrets
import sys
import tempfile
import time
from urllib.parse import parse_qs, urlencode, urlsplit
import webbrowser


CALLBACK = "http://127.0.0.1:8765/callback"


class ExportError(Exception):
    """A message suitable for display without including API or login details."""


def request_json(host, path, *, token=None, form=None):
    # Use a new HTTPS connection to a fixed host. Never follow redirects with credentials.
    conn = http.client.HTTPSConnection(host, timeout=20)
    headers = {"Accept": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    if form:
        headers["Content-Type"] = "application/x-www-form-urlencoded"
    try:
        conn.request("POST" if form else "GET", path, urlencode(form) if form else None, headers)
        response = conn.getresponse()
        if response.status == 429:
            delay = response.getheader("Retry-After", "")
            wait = f"Wait {delay} seconds." if delay.isdecimal() else "Try again later."
            raise ExportError("Spotify request limit reached. " + wait)
        if response.status in (401, 403):
            raise ExportError("Spotify denied access. Check your app and account permissions.")
        if response.status != 200:
            raise ExportError(f"Spotify returned HTTP {response.status}. No snapshot saved.")
        data = json.loads(response.read())
        if not isinstance(data, dict):
            raise ExportError("Unexpected response from Spotify.")
        return data
    finally:
        conn.close()


def authorize(client_id, scopes):
    state = secrets.token_urlsafe(32)
    verifier = secrets.token_urlsafe(64)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=")
    url = "https://accounts.spotify.com/authorize?" + urlencode({
        "response_type": "code", "client_id": client_id, "redirect_uri": CALLBACK,
        "scope": " ".join(scopes), "state": state, "code_challenge_method": "S256",
        "code_challenge": challenge,
    })

    class Callback(BaseHTTPRequestHandler):
        timeout = 4

        def log_message(self, *args):
            pass  # The request line contains a one-time code.

        def do_GET(self):
            target = urlsplit(self.path)
            params = parse_qs(target.query)
            if (self.headers.get("Host") != urlsplit(CALLBACK).netloc
                    or target.path != "/callback" or params.get("state") != [state]):
                self.send_error(400)
                return
            codes = params.get("code", [])
            self.server.code = codes[0] if len(codes) == 1 and "error" not in params else ""
            self.send_response(200)
            self.send_header("Cache-Control", "no-store")
            self.send_header("Referrer-Policy", "no-referrer")
            self.send_header("Content-Type", "text/plain; charset=utf-8")
            self.end_headers()
            self.wfile.write(b"Return to your terminal. You can close this tab.")

    with HTTPServer(("127.0.0.1", urlsplit(CALLBACK).port), Callback) as server:
        server.code = None
        server.timeout = 1
        deadline = time.monotonic() + 180
        print("Approve the read-only request in your browser within three minutes.")
        if not webbrowser.open(url):
            print("Open this address on this computer", url)
        while server.code is None and time.monotonic() < deadline:
            server.handle_request()
        if not server.code:
            raise ExportError("Sign-in was cancelled or timed out.")
    response = request_json("accounts.spotify.com", "/api/token", form={
        "grant_type": "authorization_code", "code": server.code, "redirect_uri": CALLBACK,
        "client_id": client_id, "code_verifier": verifier,
    })
    if not set(scopes).issubset(response.get("scope", "").split()) or not response.get("access_token"):
        raise ExportError("Spotify did not grant the requested read permissions.")
    return response["access_token"]


def pages(get, path):
    offset = 0
    total = None
    while True:
        page = get(f"{path}?limit=50&offset={offset}")
        rows = page["items"]
        if total is None:
            total = page["total"]
        if (not isinstance(rows, list) or page["offset"] != offset
                or total != page["total"] or offset + len(rows) > total):
            raise ExportError("The library changed during export. Please retry.")
        yield from rows
        offset += len(rows)
        if offset == total:
            return
        if not rows or not page.get("next"):
            raise ExportError("Spotify returned an incomplete list. Please retry.")


def snapshot(get, include_likes, include_playlists, playlist_id=None):
    result = {}
    skipped = 0

    def songs(path, playlist=False):
        nonlocal skipped
        for row in pages(get, path):
            # Playlist items use 'item'. Saved songs and older responses use 'track'.
            item = row.get("item", row.get("track")) if row else None
            if (not item or item.get("type") != "track" or item.get("is_local")
                    or row.get("is_local") or not item.get("name") or not item.get("artists")):
                # Keep a gap in this list so the importer blocks replacement even
                # when every remaining song matches. Omit all unavailable metadata.
                skipped += 1
                yield None
                continue
            title = item["name"]
            artist = item["artists"][0]["name"]
            album = (item.get("album") or {}).get("name", "")
            if playlist:
                yield {"track": {"trackName": title, "artistName": artist, "albumName": album}}
            else:
                yield {"track": title, "artist": artist, "album": album}

    if include_likes:
        result["tracks"] = list(songs("/me/tracks"))
    if include_playlists:
        user = get("/me").get("id")
        if not user:
            raise ExportError("Could not verify playlist ownership.")
        result["playlists"] = []
        for playlist in pages(get, "/me/playlists"):
            if not playlist or (playlist.get("owner") or {}).get("id") != user:
                continue
            key = playlist["id"]
            if playlist_id and key != playlist_id:
                continue
            if not re.fullmatch("[A-Za-z0-9]+", key):
                raise ExportError("Spotify returned an invalid playlist ID.")
            items = list(songs(f"/playlists/{key}/items", playlist=True))
            result["playlists"].append({"name": playlist["name"], "items": items})
        if playlist_id and not result["playlists"]:
            raise ExportError("This playlist was not found among your own playlists.")
    return result, skipped


def save_snapshot(data, directory):
    # A fresh private file every time. Never overwrite a previous export.
    with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8", dir=directory, delete=False,
                                     prefix="spotify-library-", suffix=".json") as output:
        try:
            json.dump(data, output, ensure_ascii=False, separators=(",", ":"))
            output.flush()
            if os.fstat(output.fileno()).st_size > 16 * 1024 * 1024:
                raise ExportError("The snapshot exceeds 16 MiB. Use --liked-only or --playlist-id.")
        except BaseException:
            Path(output.name).unlink(missing_ok=True)
            raise
    return output.name


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--client-id", default=os.environ.get("SPOTIFY_CLIENT_ID"),
                        help="Public client ID of your personal Spotify app")
    parser.add_argument("--directory", type=Path, default=Path.home(), help="Output folder (default: home)")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--liked-only", action="store_true", help="Only Liked Songs")
    mode.add_argument("--playlists-only", action="store_true", help="Only playlists you own")
    mode.add_argument("--playlist-id", help="Only one Spotify playlist you own, by ID")
    args = parser.parse_args()
    if not args.client_id or not args.directory.is_dir():
        parser.error("Provide a client ID and an existing output folder. See docs/spotify-export.md.")
    scopes = []
    likes = not (args.playlists_only or args.playlist_id)
    if likes:
        scopes.append("user-library-read")
    if not args.liked_only:
        scopes.append("playlist-read-private")
    token = authorize(args.client_id, scopes)

    def get(path):
        return request_json("api.spotify.com", "/v1" + path, token=token)

    data, skipped = snapshot(get, likes, not args.liked_only, args.playlist_id)
    filename = save_snapshot(data, args.directory)
    liked_count = sum(row is not None for row in data.get("tracks", []))
    print(f"Saved {liked_count} liked songs and {len(data.get('playlists', []))} playlists.")
    print(f"Skipped {skipped} unavailable, local or non-song entries.")
    print(filename)


if __name__ == "__main__":
    try:
        main()
    except ExportError as error:
        sys.exit(str(error))
    except (OSError, http.client.HTTPException, ValueError, KeyError, TypeError, AttributeError, IndexError):
        sys.exit("Export failed. Check your network, local callback port and output folder.")
