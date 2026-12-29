#!/usr/bin/env python3
"""Host-side end-to-end test of the app's patched web page in desktop Chrome (Playwright).

Serves app/src/main/assets/web as /web and the official models as /models, transcribes two
TTS WAV files (English + Chinese) through the official WASM engine, and reads the result with
the same window.__tinyasrGetPlainText() used by the Android copy button.

No third-party TTS audio is stored in the repository. If WAV fixtures are not supplied with
--en-wav/--zh-wav, they are synthesized on the fly (Windows SAPI voices) into a temp directory
that is never part of the app or source release.

Usage: python tools/e2e_web_test.py [--models DIR] [--en-wav FILE] [--zh-wav FILE]
"""
import argparse, http.server, json, os, re, socketserver, subprocess, sys, tempfile, threading, urllib.parse

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SAMPLE_DIR = os.path.join(tempfile.gettempdir(), "tinyasr-e2e-samples")

def make_tts(out_path, voice, text):
    """Synthesize a 16 kHz mono 16-bit PCM WAV with Windows SAPI (local test only, not redistributed)."""
    ps = (
        "Add-Type -AssemblyName System.Speech; "
        "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; "
        f"$s.SelectVoice('{voice}'); "
        "$fmt = New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(16000, "
        "[System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, "
        "[System.Speech.AudioFormat.AudioChannel]::Mono); "
        f"$s.SetOutputToWaveFile('{out_path}', $fmt); "
        f"$s.Speak([System.Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('{__import__('base64').b64encode(text.encode('utf-8')).decode()}'))); "
        "$s.SetOutputToNull(); $s.Dispose()"
    )
    subprocess.run(["powershell", "-NoProfile", "-Command", ps], check=True, timeout=60)

def ensure_sample(path, voice, text):
    if path:
        if not os.path.isfile(path):
            raise SystemExit(f"WAV fixture not found: {path}")
        return path
    os.makedirs(SAMPLE_DIR, exist_ok=True)
    out = os.path.join(SAMPLE_DIR, f"{voice}.wav")
    if not os.path.isfile(out) or os.path.getsize(out) < 1000:
        try:
            make_tts(out, voice, text)
        except Exception as e:
            raise SystemExit(
                "No WAV fixture supplied and on-the-fly TTS synthesis failed (" + str(e) + "). "
                "Pass --en-wav and --zh-wav with your own test recordings instead.")
    return out

def make_handler(web_dir, models_dir):
    class H(http.server.BaseHTTPRequestHandler):
        def log_message(self, fmt, *args):
            pass
        def do_GET(self):
            p = urllib.parse.urlparse(self.path).path
            if p.startswith('/web/'):
                rel = p[len('/web/'):]
                if rel in ('index.html', 'tinyasr.wasm', 'tinyasr-relaxed.wasm'):
                    fp = os.path.join(web_dir, rel)
                    ctype = 'text/html; charset=utf-8' if rel.endswith('.html') else 'application/wasm'
                else:
                    self.send_error(404); return
            elif p.startswith('/models/'):
                name = p[len('/models/'):]
                if '/' in name or '..' in name:
                    self.send_error(404); return
                fp = os.path.join(models_dir, name)
                ctype = 'application/gzip'
            else:
                self.send_error(404); return
            if not os.path.isfile(fp):
                self.send_error(404); return
            data = open(fp, 'rb').read()
            self.send_response(200)
            self.send_header('Content-Type', ctype)
            self.send_header('Content-Length', str(len(data)))
            self.send_header('Cache-Control', 'no-store')
            self.end_headers()
            try:
                self.wfile.write(data)
            except Exception:
                pass
    return H

class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--web', default=os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'web'))
    ap.add_argument('--models', default=os.path.join(os.path.dirname(ROOT), 'tinyasr', 'models'))
    ap.add_argument('--chrome', default=r'C:\Program Files\Google\Chrome\Application\chrome.exe')
    ap.add_argument('--en-wav', default=None, help='English test WAV (16 kHz mono)')
    ap.add_argument('--zh-wav', default=None, help='Chinese test WAV (16 kHz mono)')
    ap.add_argument('--port', type=int, default=8771)
    args = ap.parse_args()

    en_wav = ensure_sample(args.en_wav, 'Microsoft Zira Desktop',
                           'Hello. This is a test of offline speech recognition. The quick brown fox jumps over the lazy dog.')
    zh_wav = ensure_sample(args.zh_wav, 'Microsoft Huihui Desktop',
                           '你好，这是一个离线语音识别测试。今天天气很好，我们一起来测试语音转文字功能。')

    httpd = Server(('127.0.0.1', args.port), make_handler(args.web, args.models))
    threading.Thread(target=httpd.serve_forever, daemon=True).start()

    from playwright.sync_api import sync_playwright
    tests = [
        ('English', en_wav, '英语 / 俄语 / 乌克兰语'),
        ('Chinese', zh_wav, '中文（简体 / 繁体）'),
    ]
    ok = True
    with sync_playwright() as pw:
        browser = pw.chromium.launch(executable_path=args.chrome, headless=True,
                                     args=['--disable-gpu', '--autoplay-policy=no-user-gesture-required'])
        # The page ships a CSP without 'unsafe-eval'; Playwright's own wait_for_function/evaluate helpers need
        # eval, so bypass CSP only for the test harness. CSP-active boot is verified separately with
        # headless Chrome --dump-dom (see TEST-REPORT.md).
        context = browser.new_context(bypass_csp=True)
        page = context.new_page()
        page.on('pageerror', lambda e: print('PAGEERROR:', e, file=sys.stderr))
        page.goto(f'http://127.0.0.1:{args.port}/web/index.html')
        page.wait_for_function("document.getElementById('status').textContent.includes('准备就绪')", timeout=90000)
        print('boot:', page.locator('#status').inner_text())
        # v1.5.1: recognition context (hotwords/terms) set for this test run via the page hook
        page.evaluate("window.__tinyasrSetContext({title: 'TinyASR 热词', description: '离线语音识别测试', caption: 'Hello 测试', score: 2.0})")
        # v1.1.1/v1.2 UI checks: duplicate web headings hidden, Chinese model names, CSP meta,
        # v1.2 recording state strip + result character counter + share-import hook.
        checks = page.evaluate("""() => ({
            h1Display: getComputedStyle(document.querySelector('main > h1')).display,
            subDisplay: getComputedStyle(document.querySelector('main > .sub')).display,
            csp: !!document.querySelector('meta[http-equiv="Content-Security-Policy"]'),
            option0: document.querySelector('#model option[value="0"]')?.textContent || '',
            optionZh: Array.from(document.querySelectorAll('#model option')).find(o => o.textContent.includes('中文'))?.textContent || '',
            recState: !!document.getElementById('recState'),
            recTime: document.getElementById('recTime')?.textContent || '',
            recLevel: !!document.querySelector('#recLevel > i'),
            charCount: document.getElementById('charCount')?.textContent || '',
            shareHook: typeof window.__tinyasrImportSharedFile === 'function',
            timelineHook: typeof window.__tinyasrGetTimelineEncoded === 'function'
                && typeof window.__tinyasrRecordingTimelineEncoded === 'function'
                && typeof window.__tinyasrTimelineData === 'function',
            contextHook: typeof window.__tinyasrGetContext === 'function' && typeof window.__tinyasrSetContext === 'function',
            contextValue: window.__tinyasrGetContext(),
            micHeight: Math.round(document.getElementById('mic').getBoundingClientRect().height),
            barColumns: getComputedStyle(document.querySelector('.bar')).gridTemplateColumns
        })""")
        print('ui-checks:', checks)
        if (checks.get('h1Display') != 'none' or checks.get('subDisplay') != 'none' or not checks.get('csp')
                or '英语' not in checks.get('option0', '')
                or not checks.get('recState') or not checks.get('recLevel') or not checks.get('shareHook')
                or not checks.get('timelineHook')
                or not checks.get('contextHook') or (checks.get('contextValue') or {}).get('title') != 'TinyASR 热词'
                or abs((checks.get('contextValue') or {}).get('score', 0) - 2.0) > 1e-6
                or '字' not in checks.get('charCount', '') or checks.get('micHeight', 0) < 48):
            ok = False
        for label, wav, model_label in tests:
            prev = page.locator('#status').inner_text()
            page.select_option('#model', label=model_label)
            page.set_input_files('#file', wav)
            try:
                page.wait_for_function(
                    "(prev) => { const s = document.getElementById('status').textContent; return s.startsWith('完成') && s !== prev; }",
                    arg=prev, timeout=180000)
            except Exception as e:
                print(f'[{label}] TIMEOUT: {e}', file=sys.stderr)
                print('  status:', page.locator('#status').inner_text(), file=sys.stderr)
                ok = False
                continue
            status = page.locator('#status').inner_text()
            plain = page.evaluate('window.__tinyasrGetPlainText()')
            encoded = page.evaluate('window.__tinyasrGetTextEncoded()')
            print(f'[{label}] status: {status}')
            print(f'[{label}] transcript ({len(plain)} chars): {plain}')
            print(f'[{label}] encoded-length: {len(encoded)}')
            try:
                page.wait_for_function(
                    "n => (document.getElementById('charCount')?.textContent || '') === n + ' 字'",
                    arg=len(plain), timeout=5000)
            except Exception as e:
                print(f'[{label}] char count did not settle: {e}', file=sys.stderr)
            shown = page.evaluate("document.getElementById('charCount')?.textContent || ''")
            print(f'[{label}] result char count: {shown}')
            if shown != f'{len(plain)} 字':
                ok = False
            if not plain.strip():
                ok = False
            # v1.4.1: the result is a timeline (one row per sentence, start/end labels), not raw text.
            tl = page.evaluate(r"""() => {
                const segs = Array.from(document.querySelectorAll('#out .tl-seg[data-p]'));
                const data = window.__tinyasrTimelineData ? window.__tinyasrTimelineData() : null;
                return {
                    segs: segs.length,
                    firstLabel: segs[0] ? (segs[0].querySelector('.tl-ts')?.innerText || '').replace(/\s+/g, ' ') : '',
                    firstText: segs[0] ? (segs[0].querySelector('.tl-text')?.textContent || '') : '',
                    clickable: !!document.querySelector('#out .tl-seg .tl-ts.click'),
                    header: document.querySelector('#out .tl-para .tl-head')?.innerText || '',
                    paragraphs: data ? data.paragraphs.length : -1,
                    segmentCount: data ? data.segmentCount : -1,
                    hint: document.querySelector('#resultInfo .tl-hint')?.textContent || '',
                    empty: !!document.querySelector('#out .empty')
                };
            }""")
            print(f'[{label}] timeline: {tl}')
            t_ok = (tl['segs'] >= 2 and tl['paragraphs'] == 1 and tl['segmentCount'] == tl['segs']
                    and not tl['empty'] and tl['clickable'] and tl['firstText'].strip() != ''
                    and re.match(r'^\d{2}:\d{2}\s*→\s*\d{2}:\d{2}$', tl['firstLabel']) is not None
                    and tl['firstText'].strip() in plain
                    and re.search(r'\d{2}:\d{2}', tl['header']) is not None
                    and '时间轴' in tl['hint'])
            if not t_ok:
                ok = False
            # clicking the second row's time label seeks the player to that row; the row highlights while playing
            if tl['segs'] >= 2:
                second = page.locator('#out .tl-seg').nth(1)
                second_start = float(second.get_attribute('data-s'))
                second_end = float(second.get_attribute('data-e'))
                second.click(position={'x': 20, 'y': 20})
                page.wait_for_timeout(500)
                pb = page.evaluate("""() => {
                    const pl = document.getElementById('player');
                    const act = document.querySelector('#out .tl-seg.active');
                    return { t: pl.currentTime, playing: !pl.paused,
                             active: act ? act.dataset.s : '', now: document.querySelectorAll('#out .w.now').length };
                }""")
                print(f'[{label}] timeline playback: {pb}')
                if not (pb['t'] >= second_start - 0.05 and pb['t'] <= second_end + 0.6
                        and pb['active'] != '' and abs(float(pb['active']) - second_start) < 0.01):
                    ok = False
                # v1.4.2: when the selected sentence is outside the visible result area, it is scrolled into view
                page.evaluate("""() => { const o = document.getElementById('out'); o.style.minHeight = '60px'; o.style.maxHeight = '120px'; o.scrollTop = 0; }""")
                page.locator('#out .tl-seg .tl-ts.click').nth(tl['segs'] - 1).click()
                page.wait_for_timeout(600)
                vis = page.evaluate("""() => {
                    const o = document.getElementById('out');
                    const a = document.querySelector('#out .tl-seg.active');
                    if (!a) return { active: false };
                    const or = o.getBoundingClientRect(), ar = a.getBoundingClientRect();
                    return { active: true, top: ar.top - or.top, bottom: ar.bottom - or.top, h: or.height, scrollTop: o.scrollTop };
                }""")
                print(f'[{label}] timeline auto-scroll: {vis}')
                if not (vis.get('active') and vis.get('top', -99) >= -1
                        and vis.get('bottom', 9999) <= vis.get('h', 0) + 1 and vis.get('scrollTop', 0) > 0):
                    ok = False
                page.evaluate("""() => { const o = document.getElementById('out'); o.style.minHeight = ''; o.style.maxHeight = '';
                    const pl = document.getElementById('player'); pl.pause(); pl.currentTime = 0; }""")
            # live (uncommitted) words render as a distinct "识别中" row and disappear when committed/empty
            live = page.evaluate("""() => {
                openW = [{text: '实时', start: 20.0, end: 20.3, join: true}, {text: '预览', start: 20.3, end: 20.6, join: true}];
                tail = [];
                show();
                const el = document.querySelector('#out .tl-live');
                const txt = el ? el.textContent : '';
                openW = []; tail = []; show();
                return { txt: txt, gone: !document.querySelector('#out .tl-live') };
            }""")
            print(f'[{label}] timeline live: {live}')
            if '识别中' not in live['txt'] or '实时预览' not in live['txt'] or not live['gone']:
                ok = False
            # the saved-recording timeline helper returns the same cues as a JSON array when audio is present
            rec_tl = page.evaluate("""() => {
                recAudio = [new Float32Array(1600)];
                let s = '';
                try { s = decodeURIComponent(window.__tinyasrRecordingTimelineEncoded()); } finally { recAudio = []; }
                return s;
            }""")
            try:
                rl = json.loads(rec_tl)
            except Exception:
                rl = []
            print(f'[{label}] recording-timeline cues: {len(rl)}')
            if not (isinstance(rl, list) and len(rl) == tl['segs'] and all('startMs' in x and 'endMs' in x and x.get('text') for x in rl)):
                ok = False
            # v1.5.0: the last file-transcription result (used by native "重新转写") matches the visible result
            lr = page.evaluate("JSON.parse(decodeURIComponent(window.__tinyasrGetLastTranscriptionEncoded()))")
            lr_segs = len(((lr.get('timeline') or {}).get('paragraphs') or [{}])[0].get('segments') or [])
            print(f'[{label}] last-transcription: state={lr.get("state")} lang={lr.get("lang")} chars={len(lr.get("text") or "")} timeline_segs={lr_segs}')
            if not (lr.get('state') == 'done' and (lr.get('text') or '').strip() == plain.strip()
                    and (lr.get('timeline') or {}).get('segmentCount') == tl['segs'] and lr_segs == tl['segs']):
                ok = False
            # v1.5.1: the worker applied the context to the file-transcription engine call
            ctx = page.evaluate("window.__tinyasrLastContext")
            print(f'[{label}] context applied: {ctx}')
        if not (isinstance(ctx, dict) and ctx.get('kind') == 'file' and ctx.get('titleChars') == 10
                    and ctx.get('descriptionChars') == 8 and ctx.get('captionChars') == 8
                    and abs(ctx.get('score', 0) - 2.0) < 1e-6):
                ok = False
        # v1.6.2: the diagnostic snapshot collects state/counts/errors but never transcript text.
        snap = page.evaluate("JSON.parse(window.__tinyasrDiagnosticSnapshot())")
        snap_text = page.evaluate("window.__tinyasrDiagnosticSnapshot()")
        print(f'[diagnostics] schema={snap.get("schema")} ready={snap.get("page", {}).get("ready")} '
              f'chars={snap.get("transcript", {}).get("chars")} segments={snap.get("transcript", {}).get("timelineSegments")}')
        if not (snap.get('schema') == 1 and snap.get('page', {}).get('ready')
                and snap.get('transcript', {}).get('chars', 0) > 0
                and 'text' not in snap.get('transcript', {})
                and 'text' not in (snap.get('lastTranscription') or {})
                and 'text' not in (snap.get('engine') or {})):
            ok = False
        # a file that cannot be decoded must end in state=error (so re-transcription can report failure)
        bad = os.path.join(tempfile.gettempdir(), 'tinyasr-bad-audio.wav')
        with open(bad, 'wb') as f:
            f.write(b'this is not an audio file')
        page.set_input_files('#file', bad)
        page.wait_for_function(
            "() => { try { return JSON.parse(decodeURIComponent(window.__tinyasrGetLastTranscriptionEncoded())).state === 'error'; } catch (e) { return false; } }",
            timeout=30000)
        er = page.evaluate("JSON.parse(decodeURIComponent(window.__tinyasrGetLastTranscriptionEncoded()))")
        print(f'[error-state] state={er.get("state")} error={str(er.get("error"))[:80]}')
        if not (er.get('state') == 'error' and er.get('error')):
            ok = False
        # v1.5.1: the worker applies context for live start and replay too (real WASM set_context)
        page.evaluate("""() => {
            window.__tinyasrLastContext = null;
            const m = MODELS.find(x => x.file === 'en-ru-uk.tzf');
            worker.postMessage({ type: 'start', file: m.file, lang: 'en', context: window.__tinyasrGetContext() });
        }""")
        try:
            page.wait_for_function("() => window.__tinyasrLastContext && window.__tinyasrLastContext.kind === 'session'", timeout=15000)
            sctx = page.evaluate("window.__tinyasrLastContext")
            print('[worker] start context:', sctx)
            if not (sctx.get('kind') == 'session' and sctx.get('titleChars') == 10 and sctx.get('descriptionChars') == 8
                    and sctx.get('captionChars') == 8 and abs(sctx.get('score', 0) - 2.0) < 1e-6):
                ok = False
        except Exception as e:
            print('[worker] start context timeout:', e, file=sys.stderr)
            ok = False
        page.evaluate("""() => {
            window.__tinyasrLastContext = null;
            const m = MODELS.find(x => x.file === 'en-ru-uk.tzf');
            worker.postMessage({ type: 'replay', file: m.file, lang: 'en', chunks: [], finish: true, context: window.__tinyasrGetContext() });
        }""")
        try:
            page.wait_for_function("() => window.__tinyasrLastContext && window.__tinyasrLastContext.kind === 'session' && window.__tinyasrLastContext.titleChars === 10", timeout=15000)
            rctx = page.evaluate("window.__tinyasrLastContext")
            print('[worker] replay context:', rctx)
            if not (rctx.get('kind') == 'session' and rctx.get('titleChars') == 10 and rctx.get('descriptionChars') == 8
                    and rctx.get('captionChars') == 8 and abs(rctx.get('score', 0) - 2.0) < 1e-6):
                ok = False
        except Exception as e:
            print('[worker] replay context timeout:', e, file=sys.stderr)
            ok = False
        cleared = page.evaluate("() => { window.__tinyasrSetContext(null); return window.__tinyasrGetContext(); }")
        print('[context] cleared default:', cleared)
        if not (isinstance(cleared, dict) and cleared.get('title') == '' and cleared.get('description') == ''
                and cleared.get('caption') == '' and cleared.get('score') == 0):
            ok = False
        # v1.6.2: simulate an engine failure; the page must stop the session, rebuild the worker and recover.
        page.evaluate("window.__tinyasrSimulateEngineError('RuntimeError: unreachable at simulated capacity_overflow')")
        page.wait_for_function(
            "() => { try { const s = JSON.parse(window.__tinyasrDiagnosticSnapshot()); "
            "return s.page.ready && !s.page.engineDead && !s.page.engineRecovering && s.page.recoveryCount >= 1; } "
            "catch (e) { return false; } }", timeout=30000)
        rs = page.evaluate("JSON.parse(window.__tinyasrDiagnosticSnapshot())")
        rstatus = page.inner_text('#status')
        print(f'[recovery] ready={rs["page"]["ready"]} recoveryCount={rs["page"]["recoveryCount"]} '
              f'lastError={str(rs["engine"]["lastError"])[:70]} status={rstatus[:60]}')
        if not (rs['page']['workerPresent'] and rs['page']['recoveryCount'] >= 1
                and 'simulated capacity_overflow' in str(rs['engine']['lastError'])
                and ('恢复' in rstatus or 'recovered' in rstatus.lower())
                and 'text' not in (rs.get('lastTranscription') or {})):
            ok = False
        # after recovery a normal file transcription must work again with the rebuilt worker (model reloads)
        page.set_input_files('#file', en_wav)
        page.wait_for_function(
            "() => { try { const s = JSON.parse(decodeURIComponent(window.__tinyasrGetLastTranscriptionEncoded())); "
            "return s.state === 'done' && (s.text || '').trim().length > 0; } catch (e) { return false; } }",
            timeout=90000)
        after = page.evaluate("JSON.parse(decodeURIComponent(window.__tinyasrGetLastTranscriptionEncoded()))")
        print(f'[recovery] file transcription after recovery: state={after.get("state")} chars={len(after.get("text") or "")}')
        if not (after.get('state') == 'done' and (after.get('text') or '').strip()):
            ok = False
        browser.close()
    httpd.shutdown()
    print('E2E_OK' if ok else 'E2E_FAILED')
    return 0 if ok else 1

if __name__ == '__main__':
    sys.exit(main())
