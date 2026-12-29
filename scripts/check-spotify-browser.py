#!/usr/bin/env python3
"""Exercise the packaged phone importer against test data only. All requests are intercepted."""
import json
import sys
from pathlib import Path
from playwright.sync_api import expect, sync_playwright

root = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(root / 'scripts'))
from spotify_export import snapshot

assets = root / 'app/src/main/assets/remote'
origin = 'http://127.0.0.1:8787'
first = {'track': 'First', 'artist': 'Group', 'album': 'Album', 'uri': 'spotify:track:private'}
second = dict(first, track='Second')
song = {'id': 'video000001', 'title': 'First', 'artist': 'Group', 'album': 'Album'}
other = dict(song, title='Second (Live)', id='video000002')


def exercise(browser, width):
    page = browser.new_page(viewport={'width': width, 'height': 680}, is_mobile=True, has_touch=True)
    page.set_default_timeout(6000)
    errors, queries, saves = [], [], []
    page.on('pageerror', lambda error: errors.append(str(error)))
    live = dict(version='1', queue=[], rights=0, rightsVersion=1, repeat=0, slots=200, position=0)
    target = dict(id='existing', version='1', title='My TV list', count=17)

    def respond(route):
        req = route.request
        assert req.url.startswith(origin + '/')
        if req.method == 'GET':
            route.fulfill(path=assets / (req.url[len(origin) + 1:] or 'index.html'))
            return
        data = req.post_data_json
        assert 'private' not in req.post_data
        op = data['op']
        if op != 'pair':
            assert req.headers['x-session'] == 'session'
        if op == 'matchSong':
            assert live['rights'] & 1 and set(data) == {'op', 'q'}
            queries.append(data['q'])
            if queries[-1] == 'Fail Group':
                route.fulfill(json={'error': 'Lookup failed.'})
                return
            rows = {'First Group': [other, song], 'Second Group': [other], 'Missing Group': []}
            route.fulfill(json={'tracks': rows[queries[-1]]})
            return
        if op == 'saveList':
            saves.append(data)
            if 'id' in data and target['version'] != data['version']:
                route.fulfill(json={'error': 'This playlist changed.'})
                return
            route.fulfill(json=dict(id=data.get('id', 'new'), title=data['title'], version='2', count=len(data['ids'])))
            return
        route.fulfill(json={'pair': {'token': 'session'}, 'state': live, 'lists': {'lists': [target]}}[op])

    def button(name):
        return page.get_by_role('button', name=name, exact=True)

    def upload(value):
        button('Import Spotify file').click()
        with page.expect_file_chooser() as pending:
            button('Choose JSON files').click()
        pending.value.set_files({'name': 'export.json', 'mimeType': 'application/json',
                                 'buffer': json.dumps(value).encode()})

    page.route('**/*', respond)
    page.goto(origin)
    button('Request access').click()
    button('Playlists').click()
    expect(page.locator('#library')).to_contain_text('Choose Access')
    expect(button('Import Spotify file')).to_have_count(0)
    expect(button('Connect Spotify')).to_have_count(0)
    live.update(rights=1, rightsVersion=2)
    upload({'private': 'irrelevant'})
    expect(page.locator('#toast')).to_contain_text('YourLibrary.json')
    upload({'tracks': [first, dict(first, track='Missing'), first],
            'playlists': [{'name': 'My list', 'items': [{'track': {'trackName': 'Second', 'artistName': 'Group'}}]}]})
    expect(button('Match 3 songs')).to_be_visible()
    assert not queries and not saves
    button('Match 3 songs').click()
    expect(page.locator('#spotifyImport')).to_contain_text('2 of 3 songs selected')
    assert queries == ['First Group', 'Missing Group']
    expect(page.get_by_label('Save to')).to_be_disabled()
    assert page.evaluate('document.documentElement.scrollWidth <= innerWidth')
    out = assets.parents[4] / '.tools/phone-remote'
    out.mkdir(exist_ok=True, parents=True)
    page.screenshot(path=out / f'{browser.browser_type.name}-{width}-spotify.png')
    button('Review and save').click()
    button('Close').click()
    assert not saves
    button('Review and save').click()
    button('Create playlist').click()
    button('Import another list').click()
    assert saves[0]['ids'] == [song['id'], song['id']] and saves[0]['title'] == 'Liked Songs'
    assert 'version' not in saves[0] and 'id' not in saves[0]
    page.get_by_label('Spotify playlist').select_option('1')
    button('Match 1 song').click()
    expect(button('Review and save')).to_be_disabled()
    page.get_by_label('1. Second · Group').select_option('1')
    page.get_by_label('Save to').select_option('1')
    button('Review and save').click()
    expect(page.locator('#choices')).to_contain_text('replaces all 17 songs')
    assert len(saves) == 1
    target['version'] = '2'
    button('Replace playlist').click()
    expect(page.locator('#toast')).to_have_text('This playlist changed.')
    assert saves[1]['ids'] == [other['id']] and saves[1]['id'] == 'existing' and saves[1]['version'] == '1'
    button('‹ All playlists').click()
    upload({'tracks': [first] * 200 + [second]})
    expect(button('Match 200 songs')).to_be_visible()
    page.get_by_label('Songs to import').select_option('1')
    button('Match 1 song').click()
    expect(page.get_by_label('New TV playlist name')).to_have_value('Liked Songs · Part 2')
    button('‹ All playlists').click()
    # Pass an actual helper snapshot through the review guard. Every available
    # track matches, but the missing source entry must prevent replacement.
    sample = {'type': 'track', 'name': 'First', 'artists': [{'name': 'Group'}]}
    data, skipped = snapshot(lambda _: {'items': [{'track': sample}, {'track': None}],
                                        'total': 2, 'offset': 0, 'next': None}, True, False)
    assert skipped == 1
    upload(data)
    button('Match 1 song').click()
    expect(page.locator('#spotifyImport')).to_contain_text('1 unsupported entry')
    expect(page.get_by_label('Save to')).to_be_disabled()
    button('‹ All playlists').click()
    page.evaluate("""() => {
      const send = window.fetch;
      window.fetch = (path, request) => {
        if (JSON.parse(request.body).q !== 'Wait Group') return send(path, request);
        window.lookup = request.signal;
        return new Promise((_, fail) => request.signal.addEventListener('abort', () => fail(Error('Cancelled'))));
      };
    }""")
    upload({'tracks': [dict(first, track='Wait'), first]})
    button('Match 2 songs').click()
    page.wait_for_function('!!window.lookup')
    button('Cancel').click()
    assert page.evaluate('window.lookup.aborted')
    expect(button('Match 2 songs')).to_be_visible()
    button('‹ All playlists').click()
    upload({'tracks': [dict(first, track='Fail')]})
    button('Match 1 song').click()
    expect(page.locator('#spotifyImport')).to_contain_text('Nothing was saved')
    live.update(rights=0, rightsVersion=3)
    expect(page.locator('#spotifyImport')).to_have_count(0)
    assert len(saves) == 2 and not errors, errors
    page.close()
    print(f'Spotify import at {width}px passed')


if __name__ == '__main__':
    with sync_playwright() as playwright:
        for name in sys.argv[1:] or ['chromium', 'webkit']:
            session = getattr(playwright, name).launch()
            for size in (320, 390):
                exercise(session, size)
            session.close()
