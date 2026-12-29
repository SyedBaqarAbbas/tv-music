#!/usr/bin/env python3
"""Test the real remote and Pages sign-in flow in separate origins, offline."""
import base64
import hashlib
from pathlib import Path
import sys
from urllib.parse import parse_qs, urlsplit

from playwright.sync_api import expect, sync_playwright

root = Path(__file__).resolve().parents[1]
assets = root / 'app/src/main/assets/remote'
site = root / '_site'
remote = 'http://192.168.1.7:8787'
host = 'https://syedbaqarabbas.github.io/tv-music/'
redirect = host + 'spotify.html'
scopes = 'user-library-read playlist-read-private'


def exercise(browser, width):
    android = width == 390
    context = browser.new_context(user_agent='Mozilla/5.0 (Linux; Android 13)' if android else 'Mozilla/5.0', viewport={'width': width, 'height': 700}, is_mobile=True, has_touch=True)
    context.set_default_timeout(6000)
    page = context.new_page()
    live = dict(version='1', queue=[], rights=1, rightsVersion=1, repeat=0, slots=200, position=0)
    errors, api_calls, remote_calls, auth = [], [], [], {}
    context.on('weberror', lambda event: errors.append(str(event.error)))
    sample = {'type': 'track', 'name': 'First', 'artists': [{'name': 'Group'}], 'album': {'name': 'Private'}}
    cors = {'Access-Control-Allow-Origin': 'https://syedbaqarabbas.github.io',
            'Access-Control-Allow-Headers': 'authorization, content-type'}

    def respond(route):
        req = route.request
        url = urlsplit(req.url)
        query = parse_qs(url.query)
        assert 'tv-session' not in req.url
        if req.url.startswith(remote + '/'):
            if req.method == 'GET':
                route.fulfill(path=assets / (url.path[1:] or 'index.html'),
                              headers={'Content-Security-Policy': "default-src 'self'; form-action 'none'"})
                return
            assert all(text not in req.post_data for text in ('Private', 'oauth-code', 'bearer-token'))
            action = req.post_data_json
            remote_calls.append(action)
            route.fulfill(json={
                'state': live, 'pair': {'token': 'tv-session'}, 'lists': {'lists': []},
                'matchSong': {'tracks': [{'title': 'First', 'artist': 'Group', 'id': 'video000001'}]},
                'saveList': dict(id='new', title='Liked Songs', version='1', count=1)
            }[action['op']])
            return
        assert 'x-session' not in req.headers
        if req.url.startswith(host):
            path = site / url.path.removeprefix('/tv-music/')
            if path.name == 'spotify.html':
                route.fulfill(content_type='text/html', body=path.read_text().replace(
                    'name="spotify-client-id" content=""', 'name="spotify-client-id" content="' + 'a'*32 + '"'))
            else:
                route.fulfill(path=path)
            return
        if req.method == 'OPTIONS':
            route.fulfill(headers=cors)
            return
        if req.url.startswith('https://accounts.spotify.com/authorize?'):
            assert query['redirect_uri'] == [redirect] and query['scope'] == [scopes]
            assert query['response_type'] == ['code'] and query['code_challenge_method'] == ['S256']
            auth.update(query)
            # Simulate sign-in isolating itself from the opening window.
            result = 'error=access_denied' if auth.get('deny') else 'code=oauth-code'
            target = redirect + '?state=' + query['state'][0] + '&' + result
            route.fulfill(headers={'Cross-Origin-Opener-Policy': 'same-origin'}, content_type='text/html',
                          body='<script>location.replace("' + target + '")</script>')
            return
        if req.url == 'https://accounts.spotify.com/api/token':
            fields = parse_qs(req.post_data)
            expected = 'dev.ytmusictv.spotify://auth/callback' if auth.get('native') else redirect
            assert fields['code'] == ['oauth-code'] and fields['redirect_uri'] == [expected]
            assert fields['client_id'] == auth['client_id'] and 'client_secret' not in fields
            digest = hashlib.sha256(fields['code_verifier'][0].encode()).digest()
            assert base64.urlsafe_b64encode(digest).decode().rstrip('=') == auth['code_challenge'][0]
            route.fulfill(headers=cors, json=dict(access_token='bearer-token', scope=scopes))
            return
        assert req.url.startswith('https://api.spotify.com/v1/')
        assert req.headers['authorization'] == 'Bearer bearer-token'
        api_calls.append(url.path)
        if url.path == '/v1/me':
            route.fulfill(headers=cors, json={'id': 'owner'})
            return
        items = {
            '/v1/me/playlists': [dict(owner=dict(id='other'), id='other', name='Followed'),
                                 dict(owner=dict(id='owner'), id='ours', name='My playlist')],
            '/v1/me/tracks': [{'track': sample}],
            '/v1/playlists/ours/items': [{'item': sample}, {'item': None}]
        }[url.path]
        offset = int(query['offset'][0])
        route.fulfill(headers=cors, json=dict(items=items[offset:offset+1], offset=offset, total=len(items),
                                              next='https://untrusted.invalid/' if offset+1 < len(items) else None))

    def tap(tab, name):
        tab.get_by_role('button', name=name, exact=True).click()

    def connect(deny=False):
        with page.expect_popup() as opened:
            tap(page, 'Connect Spotify')
        picker = opened.value
        assert picker.url.split('#')[0] == redirect
        if android and not deny:
            link = picker.locator('#android')
            expect(link).to_be_visible()
            raw = link.get_attribute('href')
            assert 'package=dev.ytmusictv.spotify;' in raw
            fields = parse_qs(urlsplit(raw).query)
            auth.update(native=True, code_challenge=fields['challenge'])
            # Exercise the actual channel, with the same code-only fragment returned
            # by the Android companion. No browser can launch an APK in this test.
            link.evaluate('(el) => el.onclick()')
            handoff = context.new_page()
            handoff.goto(redirect+'#android=1&state='+'x'*43+'&code=bad')
            if not handoff.is_closed():
                handoff.close()
            expect(picker.locator('#library')).to_be_hidden()
            handoff = context.new_page()
            handoff.goto(redirect+'#android=1&state='+fields['state'][0]+'&code=oauth-code')
            if not handoff.is_closed():
                expect(handoff).to_have_url(redirect)
                handoff.close()
        elif deny:
            auth['deny'] = True
            tap(picker, 'Use browser instead' if android else 'Continue to Spotify')
            expect(picker.locator('#status')).to_contain_text('cancelled')
            assert not api_calls
            auth.pop('deny')
            tap(picker, 'Restart sign-in')
        else:
            tap(picker, 'Continue to Spotify')
        expect(picker.locator('#library')).to_be_visible()
        assert picker.locator('#playlist option').all_text_contents() == ['Liked Songs', 'My playlist']
        assert picker.evaluate('document.documentElement.scrollWidth <= innerWidth')
        assert picker.evaluate('localStorage.length + sessionStorage.length') == 0
        return picker

    context.route('**/*', respond)
    page.goto(remote)
    tap(page, 'Request access')
    tap(page, 'Playlists')
    picker = connect(deny=True)
    assert '/v1/me/tracks' not in api_calls and '/v1/playlists/ours/items' not in api_calls
    picker.locator('#playlist').select_option('ours')
    tap(picker, 'Send to remote')
    expect(page.locator('#spotifyImport')).to_contain_text('My playlist')
    assert api_calls.count('/v1/playlists/ours/items') == 2
    assert not any(c['op'] in ('matchSong', 'saveList') for c in remote_calls)
    tap(page, 'Match 1 song')
    expect(page.get_by_label('Save to')).to_be_disabled()
    tap(page, '‹ All playlists')
    picker = connect()
    tap(picker, 'Send to remote')
    expect(page.locator('#spotifyImport')).to_contain_text('Liked Songs')
    tap(page, 'Match 1 song')
    tap(page, 'Review and save')
    tap(page, 'Create playlist')
    expect(page.locator('#spotifyImport')).to_contain_text('Saved')
    assert [row['ids'] for row in remote_calls if row['op']=='saveList'] == [['video000001']]
    tap(page, '‹ All playlists')
    picker = connect()
    live.update(rights=0, rightsVersion=2)
    tap(picker, 'Send to remote')
    expect(page.locator('#library')).to_contain_text('Choose Access')
    expect(page.locator('#spotifyImport')).to_have_count(0)
    assert not errors, errors
    context.close()
    print(f'Direct Spotify transfer at {width}px passed')


if __name__ == '__main__':
    with sync_playwright() as playwright:
        for name in sys.argv[1:] or ['chromium', 'webkit']:
            session = getattr(playwright, name).launch()
            for size in (320, 390):
                exercise(session, size)
            session.close()
