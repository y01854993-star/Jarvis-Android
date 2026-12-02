// Functional check of the HUD in a real (headless) Chromium with a mocked Android bridge.
// Run: cd tools/hud-test && npm ci && node verify_hud.js
const fs = require('fs');
const path = require('path');
const chromium = require('@sparticuz/chromium').default || require('@sparticuz/chromium');
const puppeteer = require('puppeteer-core');
const ASSETS = path.resolve(__dirname, '../../app/src/main/assets') + '/';
const bridgeJs = fs.readFileSync(ASSETS + 'hud_bridge.js', 'utf8');
const results = [];
const check = (name, ok, extra) => { results.push([name, !!ok]); console.log((ok ? 'PASS ' : 'FAIL ') + name + (ok ? '' : '  -> ' + (extra || ''))); };
(async () => {
  const browser = await puppeteer.launch({ executablePath: await chromium.executablePath(), args: [...chromium.args, '--no-sandbox'], headless: 'shell' });
  const page = await browser.newPage();
  await page.setViewport({ width: 390, height: 800, deviceScaleFactor: 1.5 });
  const errors = [];
  page.on('pageerror', e => errors.push(e.message));
  await page.evaluateOnNewDocument(() => {
    window.__calls = [];
    const rec = (n, v) => (...a) => { window.__calls.push([n, a]); return v; };
    const J = o => JSON.stringify(o);
    window.AndroidBridge = {
      sendText: rec('sendText'), toggleListen: rec('toggleListen'), setKeys: rec('setKeys'), wipeAll: rec('wipeAll'), testLocal: rec('testLocal'),
      testVoice: rec('testVoice'), testHealth: rec('testHealth'), unlock: rec('unlock'), toggleStudy: rec('toggleStudy'), setLang: rec('setLang'),
      reportProblem: rec('reportProblem'), openUrl: rec('openUrl'), skillAction: rec('skillAction', 'ok'),
      localProblems: () => J(['CRASH in main: NullPointerException @ Engine.x:10']),
      fixStats: () => J({ total: 3, fresh: 2, investigating: 0, awaiting: 1, approved: 0, rejected: 0, resolved: 0, failed: 0, noFix: 0,
        issues: [{ n: 6, title: 'Jarvis problems 2026-11-23', state: 'open', status: 'new', url: 'https://github.com/x/y/issues/6', excerpt: 'gemini: 503 | groq: 413' }],
        prs: [{ n: 9, title: 'Autofix for issue #6', url: 'https://github.com/x/y/pull/9' }], build: 'success (main)', releases: 'https://github.com/x/y/releases', actions: 'https://github.com/x/y/actions' }),
      routerStats: () => J({ mode: 'auto', providers: [{ name: 'gemini', hasKey: true, calls: 12, fail: 1, avgMs: 900, cooldownMin: 0 }, { name: 'groq', hasKey: true, calls: 4, fail: 3, avgMs: 0, cooldownMin: 2 }, { name: 'openai', hasKey: false, calls: 0, fail: 0, avgMs: 0, cooldownMin: 0 }], prefs: { coding: 'deepseek' } }),
      skillStats: () => J({ total: 5, new_this_week: 2, counts: { RECOMMENDED: 0, AWAITING_APPROVAL: 1, INTEGRATED: 0, REJECTED: 3, FAILED: 0 },
        pending: [{ id: 'a-b', repo: 'a/b', url: 'https://github.com/a/b', category: 'voice', description: 'wake word', benefits: 'offline', compatibility: 'Android library', security: 'no flags', score: 82, recommendation: 'good', status: 'AWAITING_APPROVAL', issue: 12, issue_url: 'https://github.com/x/y/issues/12' }],
        latest: [{ repo: 'a/b', status: 'AWAITING_APPROVAL' }], history: [{ ts: '2026-11-23T05:17:00Z', mode: 'light', evaluated: 6, new: 6 }] }),
      diagnoseProblemAsync: (id, text) => { window.__calls.push(['diagnoseProblemAsync', [id, text]]); setTimeout(() => window.onBridgeResult(id, J({ cause: 'Groq free tier limit', kind: 'quota_or_billing', what_to_do: 'wait', engineer_can_fix: false })), 50); },
      reportProblemToGitHub: (id, text) => { window.__calls.push(['reportProblemToGitHub', [id, text]]); setTimeout(() => window.onBridgeResult(id, 'ok'), 30); },
      askEngineer: (id, n) => { window.__calls.push(['askEngineer', [id, n]]); setTimeout(() => window.onBridgeResult(id, 'ok'), 30); },
    };
  });
  await page.goto('file://' + ASSETS + 'jarvis-hud.html', { waitUntil: 'load' });
  await page.addScriptTag({ content: bridgeJs });
  const sleep = ms => new Promise(r => setTimeout(r, ms));
  await sleep(600);
  const ev = (fn, ...a) => page.evaluate(fn, ...a);
  const calls = () => ev(() => window.__calls.map(c => c[0]));

  check('page loads without JavaScript errors', errors.length === 0, errors.join(' | '));
  check('core canvas is drawn (non-empty pixels)', await ev(() => { const c = document.getElementById('coreCanvas'); const d = c.getContext('2d').getImageData(0, 0, c.width, c.height).data; let n = 0; for (let i = 3; i < d.length; i += 40) if (d[i] > 0) n++; return n > 500; }));

  // real events coming from the app
  await ev(() => jarvisEvent({ type: 'state', c: 'listening', t: 'LISTENING' }));
  check('state event: body class + top-bar label', await ev(() => document.body.classList.contains('listening') && document.getElementById('stateLabel').textContent === 'LISTENING'));
  await ev(() => { for (let i = 0; i < 12; i++) jarvisEvent({ type: 'level', v: 0.4 + (i % 3) * 0.2 }); });
  check('level events accepted', errors.length === 0, errors.join(' | '));
  await ev(() => jarvisEvent({ type: 'state', c: 'thinking', t: 'لحظة...' }));
  check('processing state', await ev(() => document.body.classList.contains('thinking') && !document.body.classList.contains('listening') && document.getElementById('stateLabel').textContent === 'PROCESSING'));
  await ev(() => jarvisEvent({ type: 'say', c: 'j', t: 'أهلاً يا Boss' }));
  check('JARVIS reply shown', await ev(() => document.getElementById('reply').textContent === 'أهلاً يا Boss'));
  check('reply is also in the activity log', await ev(() => [...document.querySelectorAll('#log div')].some(d => d.textContent.includes('أهلاً يا Boss'))));
  await ev(() => jarvisEvent({ type: 'say', c: 'err', t: 'boom' }));
  check('error shows red reply + error state', await ev(() => document.getElementById('reply').classList.contains('err') && document.body.classList.contains('error')));
  await sleep(2800);
  check('error state clears itself', await ev(() => !document.body.classList.contains('error')));
  await ev(() => jarvisEvent({ type: 'say', c: 'j', t: '<img src=x onerror=alert(1)>' }));
  check('log text is escaped (no HTML injection)', await ev(() => !document.querySelector('#log img') && !document.querySelector('#reply img')));
  await ev(() => jarvisEvent({ type: 'state', c: '', t: 'TAP JARVIS TO SPEAK' }));
  await page.screenshot({ path: path.join(__dirname, 'shot_reference.png') });

  // input + mic
  await ev(() => { document.getElementById('setupPanel').style.display = 'none'; document.getElementById('txt').value = 'افتح يوتيوب'; });
  await page.click('#send'); await sleep(100);
  check('SEND forwards the text to the app', (await ev(() => window.__calls.filter(c => c[0] === 'sendText' && c[1][0] === 'افتح يوتيوب').length)) >= 1);
  await page.click('#hud'); await sleep(100);
  check('tapping the core toggles listening in the app', (await calls()).includes('toggleListen'));

  // try saying
  check('TRY SAYING shows 5 suggestions', (await ev(() => document.querySelectorAll('#tryList .try').length)) === 5);
  await ev(() => document.querySelector('#tryList .try').click()); await sleep(100);
  check('tapping a suggestion sends it', (await ev(() => window.__calls.filter(c => c[0] === 'sendText').length)) >= 2);

  // ENGINEER
  await ev(() => { document.getElementById('engPanel').open = true; }); await sleep(500);
  check('ENGINEER lists counters and links', await ev(() => document.querySelectorAll('#engBody .m').length >= 10 && [...document.querySelectorAll('#engBody button')].some(b => b.textContent.includes('Releases'))));
  check('ENGINEER shows the reported problem and the phone problem', await ev(() => [...document.querySelectorAll('#engBody div')].some(d => d.textContent.includes('#6')) && [...document.querySelectorAll('#engBody div')].some(d => d.textContent.includes('CRASH'))));
  await ev(() => { [...document.querySelectorAll('#engBody button')].find(b => b.textContent === 'Ask AI').click(); }); await sleep(400);
  check('Ask AI shows the diagnosis', await ev(() => document.getElementById('engBody').textContent.includes('Cause: Groq free tier limit')));
  await ev(() => { const b = [...document.querySelectorAll('#engBody button')].find(x => x.textContent.startsWith('Fix it')); b.click(); b.click(); }); await sleep(300);
  check('Fix it needs two taps then calls the engineer', (await calls()).includes('askEngineer'));
  await ev(() => { const b = [...document.querySelectorAll('#engBody button')].find(x => x.textContent === 'Open page'); b.click(); }); await sleep(100);
  check('Open page opens the GitHub URL', (await ev(() => window.__calls.filter(c => c[0] === 'openUrl' && String(c[1][0]).includes('issues/6')).length)) === 1);

  // MODELS
  await ev(() => { document.getElementById('modelPanel').open = true; }); await sleep(300);
  const models = await ev(() => document.getElementById('modelBody').textContent);
  check('MODELS shows providers, cooldown and preference', models.includes('gemini') && models.includes('paused') && models.includes('no key') && models.includes('prefer coding'), models);

  // SKILLS
  await ev(() => { document.getElementById('skillPanel').open = true; }); await sleep(300);
  check('SKILLS shows the proposal card with actions', await ev(() => document.getElementById('skillBody').textContent.includes('a/b') && [...document.querySelectorAll('#skillBody button')].some(b => b.textContent === 'Approve')));
  await ev(() => { const b = [...document.querySelectorAll('#skillBody button')].find(x => x.textContent === 'Approve'); b.click(); }); await sleep(100);
  check('Approve does NOT fire on the first tap', (await ev(() => window.__calls.filter(c => c[0] === 'skillAction').length)) === 0);
  await ev(() => { const b = [...document.querySelectorAll('#skillBody button')].find(x => x.textContent.includes('Tap again')); b.click(); }); await sleep(100);
  check('second tap sends /approve for issue 12', await ev(() => window.__calls.some(c => c[0] === 'skillAction' && c[1][0] === 12 && c[1][1] === '/approve')));

  // theme
  await ev(() => toggleTheme()); await ev(() => jarvisEvent({ type: 'state', c: 'speaking', t: 'SPEAKING' })); await sleep(200);
  check('classic design: old title, log name, hidden extras', await ev(() => document.body.classList.contains('theme-classic') && document.querySelector('header h1').textContent === 'J.A.R.V.I.S' && document.getElementById('logTitle').textContent === 'COMMAND LOG' && getComputedStyle(document.getElementById('trySay')).display === 'none'));
  check('state change keeps the chosen design', await ev(() => document.body.classList.contains('theme-classic') && document.body.classList.contains('speaking')));
  await page.screenshot({ path: path.join(__dirname, 'shot_classic.png') });
  await ev(() => toggleTheme());
  check('switching back restores the reference design', await ev(() => !document.body.classList.contains('theme-classic') && document.querySelector('header h1').textContent === 'JARVIS'));

  // language
  await ev(() => { document.getElementById('setupPanel').style.display = ''; });
  await ev(() => toggleLang()); await sleep(200);
  check('language switch tells the app (en-US) and translates labels', (await ev(() => window.__calls.some(c => c[0] === 'setLang' && c[1][0] === 'en-US'))) && (await ev(() => document.getElementById('setupPanel').textContent.includes('Performance and security'))));
  check('background is clean: no grid lines or scanlines', await ev(() => { const b = getComputedStyle(document.body).backgroundImage; return b.includes('radial-gradient') && !b.includes('repeating-linear-gradient'); }));
  check('settings explain the built-in voice needs no key or Voice ID', await ev(() => (t => t.includes('من غير مفتاح ولا Voice ID') || t.includes('no key, no Voice ID'))(document.getElementById('setupPanel').textContent)));
  check('no JavaScript errors after the whole session', errors.length === 0, errors.join(' | '));
  const failed = results.filter(r => !r[1]).length;
  console.log(`\n${results.length - failed}/${results.length} passed`);
  await browser.close();
  process.exit(failed ? 1 : 0);
})().catch(e => { console.error('HARNESS FAIL', e.message.slice(0, 500)); process.exit(2); });
