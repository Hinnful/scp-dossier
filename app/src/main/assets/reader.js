(function () {
  const root = document.getElementById('page-content');
  const App = window.App;
  let ready = false, jumped = false, touched = false, moved = false, timer = 0, last = 0, ended = false;

  root.querySelectorAll('table').forEach(t => {
    if (t.parentElement.closest('table')) return;
    const box = document.createElement('div');
    box.className = 'app-table';
    t.replaceWith(box);
    box.append(t);
  });

  // A floated picture that leaves less than 160px beside it squeezes the text into a column of letters.
  function unfloat(img) {
    let e = img;
    while (e !== root && getComputedStyle(e).float === 'none') e = e.parentElement;
    if (e === root) return;
    const s = getComputedStyle(e), room = e.parentElement.clientWidth;
    const wide = e.offsetWidth + parseFloat(s.marginLeft) + parseFloat(s.marginRight);
    if (e.offsetWidth > 120 && room - wide < 160) e.classList.add('app-block');
  }
  const pictures = [...root.querySelectorAll('img, iframe')];
  pictures.forEach(i => i.addEventListener('load', () => unfloat(i)));

  // Average brightness of a picture: 0..255, or null when a good part of it is transparent.
  async function sample(src) {
    const bitmap = await createImageBitmap(await (await fetch(src)).blob(), { resizeWidth: 32, resizeHeight: 32 });
    const c = new OffscreenCanvas(32, 32).getContext('2d');
    c.drawImage(bitmap, 0, 0);
    const d = c.getImageData(0, 0, 32, 32).data;
    let clear = 0, solid = 0, sum = 0;
    for (let i = 0; i < d.length; i += 4) {
      if (d[i + 3] < 40) { clear++; continue; }
      solid += d[i + 3]; sum += d[i + 3] * (0.21 * d[i] + 0.72 * d[i + 1] + 0.07 * d[i + 2]);
    }
    return { clear, light: solid ? sum / solid : 0, solid };
  }
  // Darkening turns the text white but leaves light gradients and pictures under it.
  async function under(e) {
    const cs = getComputedStyle(e), b = cs.backgroundImage;
    if (!e.innerText || !e.innerText.trim()) return;
    // Colours of middle brightness are left as they are too.
    const m = cs.backgroundColor.match(/rgba?\(([\d.]+), ([\d.]+), ([\d.]+)(?:, ([\d.]+))?\)/);
    const own = m && (m[4] === undefined || +m[4] > .6) ? .21 * m[1] + .72 * m[2] + .07 * m[3] : 0;
    if (own > 115 && own < 207) { e.style.setProperty('color-scheme', 'only light'); return; }
    if (b === 'none') return;
    let light = false;
    if (b.includes('gradient')) {
      const colors = [...b.matchAll(/rgba?\(([\d.]+), ([\d.]+), ([\d.]+)(?:, ([\d.]+))?\)/g)].filter(m => m[4] === undefined || +m[4] > .5);
      light = colors.length > 0 && colors.reduce((s, m) => s + .21 * m[1] + .72 * m[2] + .07 * m[3], 0) / colors.length > 140;
    } else {
      const u = b.match(/url\("(https?:[^"]+)"\)/);
      try { const s = u && await sample(u[1]); light = !!s && s.clear < 200 && s.light > 140; } catch (e) { /* not a picture we can read */ }
    }
    if (!light) return;
    if (e.offsetHeight <= 120) e.style.setProperty('color-scheme', 'only light');
    else e.style.setProperty('background-image', 'none', 'important');
  }
  if (window.darkPage) addEventListener('load', () => root.querySelectorAll('*').forEach(under));

  // Dark drawings on a transparent background vanish on a dark page: they get a light one.
  async function light(img) {
    if (!window.darkPage || img.width < 60 || !/^https?:/.test(img.src)) return;
    try {
      const s = await sample(img.src);
      if (s.clear > 200 && s.solid && s.light < 90) img.classList.add('app-light');
    } catch (e) { /* An SVG without a size or a missing file stays as it is. */ }
  }
  root.querySelectorAll('img').forEach(i => i.complete && i.naturalWidth ? light(i) : i.addEventListener('load', () => light(i)));

  const folds = () => [...root.querySelectorAll('.w-collapsible')];
  const tabs = () => [...root.querySelectorAll('.w-tabview')];
  const heads = t => [...t.querySelectorAll(':scope > .yui-nav > li')];
  const unfolded = f => f.querySelector('.collapsible-block-unfolded');

  function position() {
    if (scrollY < 8) return { y: 0 };
    let el = null;
    for (let y = 2; y < 120 && !(el && el !== root && root.contains(el)); y += 12) el = document.elementFromPoint(innerWidth / 2, y);
    if (!el || !root.contains(el) || el === root) return { y: scrollY / Math.max(1, document.documentElement.scrollHeight) };
    const r = el.getBoundingClientRect(), path = [];
    for (let e = el; e !== root; e = e.parentElement) path.unshift([...e.parentElement.children].indexOf(e));
    return { path, part: r.height ? -r.top / r.height : 0 };
  }
  function save() {
    if (!ready || jumped) return;
    const p = position();
    const room = document.documentElement.scrollHeight - innerHeight;
    p.percent = scrollY < 8 || room <= 0 ? 0 : Math.min(100, Math.max(1, Math.round(100 * scrollY / room)));
    p.folds = folds().flatMap((f, i) => unfolded(f) && getComputedStyle(unfolded(f)).display !== 'none' ? [i] : []);
    p.tabs = tabs().map(t => heads(t).findIndex(h => h.classList.contains('selected')));
    App.pos(JSON.stringify(p));
  }
  function moveTo(p) {
    if (p.path) {
      let e = root;
      for (const i of p.path) { if (!e.children[i]) break; e = e.children[i]; }
      if (e !== root) {
        const r = e.getBoundingClientRect();
        scrollTo(0, scrollY + r.top + p.part * r.height);
      }
    } else if (p.y) scrollTo(0, p.y * document.documentElement.scrollHeight);
  }
  function restore(p) {
    const f = folds();
    f.forEach((x, i) => {
      const u = unfolded(x);
      if (!u) return;
      const open = getComputedStyle(u).display !== 'none', want = p.folds && p.folds.includes(i);
      if (p.folds && open !== want) (x.querySelector((open ? '.collapsible-block-unfolded' : '.collapsible-block-folded') + ' .collapsible-block-link') || x).click();
    });
    (p.tabs || []).forEach((n, i) => { const h = tabs()[i] && heads(tabs()[i])[n]; if (h) h.click(); });
    moveTo(p);
  }
  const atEnd = () => innerHeight + scrollY >= document.documentElement.scrollHeight - 48;
  function checkEnd() {
    if (ready && !jumped && !ended && atEnd()) { ended = true; App.end(); }
  }

  addEventListener('touchmove', () => { moved = true; }, { passive: true });
  addEventListener('touchstart', () => { touched = true; }, { passive: true });
  addEventListener('scroll', () => {
    if (!ready) return;
    if (Date.now() - last > 500) { last = Date.now(); save(); }
    clearTimeout(timer);
    timer = setTimeout(() => {
      // Back in the text after a visit to the footnotes.
      if (jumped && moved && !atEnd()) jumped = false;
      save(); checkEnd(); }, 200);
  }, { passive: true });
  document.addEventListener('visibilitychange', save);
  addEventListener('hashchange', () => { jumped = location.hash.length > 1; moved = false; });
  document.addEventListener('click', save, true);
  document.addEventListener('click', e => {
    if (!ready || e.defaultPrevented || String(getSelection())) return;
    const t = e.target;
    if (t.closest('a, button, input, select, textarea, label, summary, audio, video, iframe, [onclick], .yui-nav li, .collapsible-block-link, .w-footnoteref, .hovertip')) return;
    if (getComputedStyle(t).cursor === 'pointer') return;
    App.tap();
  });

  // The timeout lets app.js attach its own handlers first.
  addEventListener('DOMContentLoaded', () => setTimeout(() => {
    pictures.forEach(unfloat);
    const p = window.savedPosition;
    if (p && location.hash.length < 2) {
      restore(p);
      // Pictures above the saved place may still change the height.
      const again = () => { if (!touched) moveTo(p); };
      root.querySelectorAll('img, iframe').forEach(i => i.addEventListener('load', () => setTimeout(again, 30)));
      addEventListener('load', () => { again(); setTimeout(again, 400); });
    }
    const paper = () => {
      const c = [document.body, document.documentElement].map(e => getComputedStyle(e).backgroundColor.match(/[\d.]+/g).map(Number)).find(c => c.length < 4 || c[3] > .5) || [255, 255, 255];
      App.back(c[0] | 0, c[1] | 0, c[2] | 0);
    };
    paper(); addEventListener('load', () => { paper(); setTimeout(paper, 1000); });
    document.documentElement.classList.add('shown');
    ready = true;
    App.shown();
    if (document.readyState === 'complete') setTimeout(checkEnd, 1500);
    else addEventListener('load', () => setTimeout(checkEnd, 1500));
  }));
})();
