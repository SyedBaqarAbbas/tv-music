#!/usr/bin/env python3
"""Run against the packaged phone files with no TV, accounts or outbound requests."""
import argparse
from pathlib import Path
from playwright.sync_api import sync_playwright, expect

root = Path(__file__).resolve().parents[1]
assets = root / 'app/src/main/assets/remote'
out = root / '.tools/phone-remote'
origin = 'http://127.0.0.1:8787'
songs = [dict(id=f'video{i:06d}', title=f'Song {i} · A very long song title', artist='The Band',
              art=f'cover{i}', entry=f'entry{i}') for i in range(1, 5)]


def exercise(browser, engine, width):
    page = browser.new_page(viewport={'width': width, 'height': 650}, is_mobile=True, has_touch=True)
    page.set_default_timeout(5000)
    errors, writes, offline = [], [], False
    log_reads = []
    page.on('pageerror', lambda error: errors.append(str(error)))
    live = dict(video=False, tv='Living room television', version='1', current='entry1', queue=songs, rights=7,
                rightsVersion=1, playing=False, running=False, next=True, previous=False, position=27000,
                duration=182000, repeat=0, shuffle=False, slots=196, undo=0, account='Demo channel')
    playlist = dict(title='Friday', tracks=songs[:2], id='demo', count=2, version='1', owner=True)

    def respond(route):
        req = route.request
        assert req.url.startswith(origin + '/')
        if req.method == 'GET':
            path = assets / (req.url[len(origin) + 1:] or 'index.html')
            route.fulfill(path=path)
            return
        data = req.post_data_json
        op = data['op']
        assert req.headers['x-tv-remote'] == '1'
        if offline:
            route.abort()
            return
        if op != 'pair':
            assert req.headers['x-session'] == 'test'
        if 'seq' in data:
            assert not writes or writes[-1]['seq'] < data['seq']
            writes.append(data)
        if op == 'control' and data['action'] == 'reverse':
            assert data['current'] == live['current'] and data['version'] == live['version']
            live.update(queue=[songs[0], *songs[:0:-1]], version='2')
        if op == 'control' and data['action'] == 'video':
            live.update(video=data['value'])
        if op == 'search' and data['kind'] == 'VIDEO':
            assert data['q'] == 'a song'
            route.fulfill(json={'tracks': [dict(songs[0], id='music_video', type='MUSIC_VIDEO', duration=230)], 'more': True})
            return
        if op == 'more':
            route.fulfill(json={'tracks':[dict(songs[2],type='UPLOAD')], 'more':False})
            return
        if op == 'playbackLogs':
            assert live['rights'] & 8
            log_reads.append(data)
            entry = '2026-12-29T13:34:00Z PLAYBACK_FAILED media3=2004 cause=HTTP_403'
            history = '\n'.join(['Playback events · ISO 8601 UTC'] + [entry] * 100)
            route.fulfill(json={'log': '' if len(log_reads) == 1 else history})
            return
        if op == 'art':
            assert data['key'] in {song['art'] for song in songs}
            route.fulfill(json={'image': 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII='})
            return
        responses = {
            'pair': {'token': 'test'}, 'state': live, 'search': {'tracks': songs},
            'control': {}, 'lists': {'lists': [playlist]}, 'openList': playlist,
            'saveList': playlist, 'accountLists': {'lists': [playlist]}, 'accountOpen': playlist,
            'accountWrite': {**playlist, 'notice': 'One missing', 'missing': [songs[1]['id']]},
            'link': {'tracks': songs, 'title': 'Shared', 'unavailable': 2}, 'bye': {'disconnected': True}
        }
        route.fulfill(json=responses[op])

    def click(name, container='body'):
        page.locator(container).get_by_role('button', name=name, exact=True).click()

    def inspect(name):
        assert page.evaluate('document.documentElement.scrollWidth <= innerWidth'), name
        small = page.locator('button:visible,input:visible').evaluate_all(
            '(els)=>els.filter(e=>e.offsetWidth<44||e.offsetHeight<44).map(e=>e.outerHTML.slice(0,80))')
        assert not small, small
        page.screenshot(path=out / f'{engine}-{width}-{name}.png')

    page.route('**/*', respond)
    page.goto(origin)
    inspect('join')
    click('Request access')
    expect(page.locator('#app')).to_be_visible()
    page.wait_for_function("document.querySelector('#cover img')?.naturalWidth===1")
    inspect('now')
    log_button = page.get_by_role('button', name='Playback logs', exact=True)
    expect(log_button).to_have_count(0)
    live.update(rights=15, rightsVersion=2)
    expect(log_button).to_be_visible()
    assert not log_reads
    log_button.click()
    expect(page.locator('#playbackLog')).to_contain_text('No events yet')
    click('Refresh', '#sheet')
    log = page.locator('#playbackLog')
    expect(log).to_contain_text('HTTP_403')
    assert log.evaluate('e => e.scrollTop > 0 && e.scrollWidth <= e.clientWidth')
    inspect('playback-logs')
    click('Close', '#sheet')
    expect(log).to_have_count(0)
    log_button.click()
    expect(log).to_contain_text('HTTP_403')
    live.update(rights=7, rightsVersion=3)
    expect(log).to_have_count(0)
    expect(log_button).to_have_count(0)
    assert len(log_reads) == 3 and not writes
    click('Queue', 'nav')
    inspect('queue')
    click('Clear upcoming')
    click('Close')
    assert not writes
    page.locator('#upcoming .info').first.click()
    click('Move down')
    page.wait_for_function('!writing')
    assert writes[-1]['entry'] == 'entry2' and writes[-1]['before'] == 'entry4'
    reverse = page.get_by_role('button', name='Reverse upcoming songs')
    reverse.click()
    expect(page.locator('#upcoming strong')).to_have_text([song['title'] for song in songs[:0:-1]])
    expect(page.locator('#pinned strong')).to_have_text(songs[0]['title'])
    live.update(queue=songs[:2], version='3', slots=198)
    expect(reverse).to_be_disabled()
    click('Search', 'nav')
    page.fill('#query', 'a song')
    click('Go')
    page.locator('#results .pick').nth(2).click()
    page.locator('#results .pick').first.click()
    inspect('search')
    click('Review 2 songs')
    click('Replace queue and play')
    click('Close')
    assert [request['action'] for request in writes] == ['move', 'reverse']
    click('Review 2 songs')
    click('Play next')
    expect(page.locator('#selection')).to_be_hidden()
    assert writes[-1]['ids'] == [songs[i]['id'] for i in (2, 0)]
    click('Videos', '#filters')
    expect(page.locator('#results')).to_contain_text('Music video · 3:50')
    click('Load more videos')
    expect(page.locator('#results')).to_contain_text('Upload')
    page.locator('#results .info').first.click()
    page.wait_for_function("previewHint().focus==='music_video' && previewHint().first==='music_video'")
    click('Play now')
    page.wait_for_function('!writing')
    assert writes[-1]['ids'] == ['music_video']
    click('Songs', '#filters')
    expect(page.locator('#results .info')).to_have_count(len(songs))
    page.fill('#query', 'https://music.youtube.com/playlist?list=PL1234567890')
    click('Go')
    expect(page.get_by_text('2 unavailable.', exact=False)).to_be_visible()
    assert not page.get_by_text('Use all', exact=False).count()
    click('Playlists', 'nav')
    page.locator('#library .info').first.click()
    click('Rename')
    page.fill('#choices input', 'New')
    click('Rename', '#sheet')
    page.wait_for_function('!writing')
    assert writes[-1]['title'] == 'New' and writes[-1]['ids'] == [t['id'] for t in songs[:2]]
    click('Save a copy to YouTube Music')
    click('Create', '#sheet')
    expect(page.get_by_text('Retry 1 song', exact=True)).to_be_visible()
    click('Retry 1 song')
    page.wait_for_function('!writing')
    assert writes[-1]['action'] == 'add' and writes[-1]['ids'] == [songs[1]['id']]
    inspect('lists')
    offline = True
    expect(page.locator('#connection')).to_contain_text('Reconnecting')
    assert 'Demo channel' not in page.locator('body').text_content()
    assert page.locator('#app').evaluate('(node)=>node.inert')
    offline = False
    expect(page.locator('#connection')).to_contain_text('Connected')
    expect(page.locator('#library')).to_contain_text('Demo channel')
    live.update(rights=0, rightsVersion=4, account='')
    expect(page.locator('#library')).to_contain_text('Choose Access')
    assert 'Demo channel' not in page.locator('body').text_content()
    click('Playing', 'nav')
    click('Use video')
    expect(page.get_by_role('button', name='Use audio', exact=True)).to_be_visible()
    assert writes[-1]['action'] == 'video' and writes[-1]['value']
    live.update(playing=True, running=True, problem='')
    click('Pause', '#transport')
    page.wait_for_function('!writing')
    assert writes[-1]['action'] == 'pause'
    live.update(playing=False, running=False, problem='Playback interrupted.')
    click('Retry playback', '#transport')
    page.wait_for_function('!writing')
    assert writes[-1]['action'] == 'retry'
    click('Disconnect')
    expect(page.locator('#join')).to_be_visible()
    assert not errors, errors
    page.close()
    print(f'{engine} {width}px passed')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('engines', nargs='*', default=['chromium', 'webkit'])
    args = parser.parse_args()
    out.mkdir(exist_ok=True, parents=True)
    with sync_playwright() as playwright:
        for name in args.engines:
            session = getattr(playwright, name).launch()
            for size in [320, 390]:
                exercise(session, name, size)
            session.close()
