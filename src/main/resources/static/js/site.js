// 노트 본문 꾸미기: 복사 버튼, Mermaid, 코드 색상, 목차
const LANGS = { js: 'JavaScript', javascript: 'JavaScript', ts: 'TypeScript', typescript: 'TypeScript', java: 'Java', python: 'Python', py: 'Python', sql: 'SQL', bash: 'Shell', sh: 'Shell', shell: 'Shell', powershell: 'PowerShell', yaml: 'YAML', yml: 'YAML', json: 'JSON', html: 'HTML', css: 'CSS', xml: 'XML', dockerfile: 'Dockerfile', text: '', plaintext: '' };
const NUMBER = /^(약 ?)?[+\-−±]?[$₩]?\d[\d,.]*\s*(%p?|원|만 ?원|억 ?원|달러|배|회|건|개|초|ms|MB|GB)?$/;
let wrapCode = false;
try { wrapCode = localStorage.getItem('wrap') === 'on'; } catch {}
const isDark = () => (document.documentElement.dataset.theme ?? (matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light')) === 'dark';

// enhance()는 편집기 미리보기(admin.js)도 같이 쓴다.
export async function enhance(root) {
  // ① 코드 블록: 언어 이름과 복사 버튼이 든 머리줄을 붙인다
  for (const code of root.querySelectorAll('pre > code:not(.language-mermaid)')) {
    const pre = code.parentElement;
    const figure = document.createElement('figure');
    figure.className = 'code';
    const bar = document.createElement('figcaption');
    const lang = code.className.match(/language-([\w+#-]+)/)?.[1] ?? '';
    bar.append(Object.assign(document.createElement('span'), { textContent: (LANGS[lang] ?? lang) || '텍스트' }));
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'copy-btn';
    button.textContent = '복사';
    button.addEventListener('click', async () => {
      await navigator.clipboard.writeText(code.textContent);
      button.textContent = '복사됨';
      setTimeout(() => (button.textContent = '복사'), 1500);
    });
    // 좁은 화면에서 넘치는 코드에만 줄바꿈 버튼이 나온다
    const wrap = document.createElement('button');
    wrap.type = 'button';
    wrap.className = 'copy-btn wrap-btn';
    wrap.textContent = '줄바꿈';
    wrap.hidden = true;
    wrap.setAttribute('aria-pressed', wrapCode);
    figure.classList.toggle('wrapped', wrapCode);
    // 한 번 고르면 모든 코드에 적용하고 기억한다
    wrap.addEventListener('click', () => {
      wrapCode = !wrapCode;
      try { localStorage.setItem('wrap', wrapCode ? 'on' : 'off'); } catch {}
      for (const f of document.querySelectorAll('.code')) {
        f.classList.toggle('wrapped', wrapCode);
        f.querySelector('.wrap-btn').setAttribute('aria-pressed', wrapCode);
      }
    });
    new ResizeObserver(() => { 
      // 줄바꿈을 끈 상태로 재야 넘치는지 알 수 있다
      figure.classList.remove('wrapped');
      wrap.hidden = pre.scrollWidth <= pre.clientWidth;
      figure.classList.toggle('wrapped', wrapCode);
    }).observe(pre);
    bar.append(wrap, button);
    pre.replaceWith(figure);
    pre.tabIndex = 0; // 넘치는 코드를 키보드로도 가로 스크롤
    figure.append(bar, pre);
  }

  // 짧은 인라인 코드는 줄 끝에서 쪼개지 않는다(--chown 등)
  // 긴 코드는 띄어쓰기에서만, 본문 글자도 --read-only나 cap-drop 같은 낱말은 통째로 줄을 바꾼다
  for (const code of root.querySelectorAll(':not(pre) > code')) {
    if (code.textContent.length <= 24) code.classList.add('short');
    else keepWords(code, /[^\s]+/g);
  }
  for (const el of root.querySelectorAll('p, li, td')) {
    for (const node of [...el.childNodes]) if (node.nodeType === Node.TEXT_NODE) keepWords(node, /[\w.]*-{1,2}[A-Za-z][\w.-]*/g);
  }

  // 넓은 표는 표만 가로로 스크롤한다
  for (const table of root.querySelectorAll('table')) {
    const box = document.createElement('div');
    box.className = 'table-box';
    table.replaceWith(box);
    box.append(table);
    // 값이 모두 숫자인 열은 자릿수를 비교하기 쉽게 오른쪽에 맞춘다
    const heads = [...(table.tHead?.rows[0]?.cells ?? [])];
    // 열이 많은 표는 좁은 화면에서 행마다 카드로 편다(CSS가 data-label을 열 이름으로 보여준다)
    if (heads.length >= 4) {
      box.classList.add('many');
      for (const row of table.tBodies[0]?.rows ?? []) [...row.cells].forEach((td, i) => { td.dataset.label = heads[i]?.textContent ?? ''; });
    }
    const rows = [...table.tBodies].flatMap((b) => [...b.rows]);
    heads.forEach((th, i) => {
      if (rows.length < 2 || !rows.every((r) => NUMBER.test(r.cells[i]?.textContent.trim() ?? ''))) return;
      for (const cell of [th, ...rows.map((r) => r.cells[i])]) cell.classList.add('num');
    });
  }

  // ② 코드 블록 색상
  if (window.hljs) {
    // 기본 묶음에 없는 언어는 글에 나올 때만 불러온다. 못 불러오면 색 없이 보인다
    await Promise.all(['dockerfile', 'dart', 'powershell', 'groovy'].filter((l) => !hljs.getLanguage(l) && root.querySelector('code.language-' + l))
      .map((l) => new Promise((done) => {
        const script = Object.assign(document.createElement('script'), { src: `/js/hljs-11.11.1/${l}.min.js`, onload: done, onerror: done });
        document.head.append(script);
      })));
    for (const code of root.querySelectorAll('pre > code:not(.language-mermaid)')) window.hljs.highlightElement(code);
  }

  // ③ Mermaid 블록을 그림으로 (있을 때만 라이브러리를 불러온다)
  const diagrams = [...root.querySelectorAll('pre > code.language-mermaid')];
  if (diagrams.length) {
    // 12.x: ELK 배치(선이 덜 엉킴)와 redux 테마가 기본. strict라 click·HTML 라벨 스크립트는 막힌다.
    const { default: mermaid } = await import('https://cdn.jsdelivr.net/npm/mermaid@12.1.0/dist/mermaid.esm.min.mjs');
    // 원래 크기로 그린 뒤 fit()이 본문 폭에 맞춘다
    const natural = { useMaxWidth: false };
    const setup = () => {
      const css = getComputedStyle(document.documentElement);
      const c = (name) => css.getPropertyValue('--' + name).trim();
      // strict라 click·HTML 라벨 스크립트는 막힌다. 색은 site.css 변수를 그대로 쓴다.
      mermaid.initialize({
        startOnLoad: false, theme: 'base', securityLevel: 'strict',
        fontFamily: getComputedStyle(document.body).fontFamily,
        themeVariables: {
          darkMode: isDark(), useGradient: false, dropShadow: 'none', fontSize: '16px', background: c('bg'),
          primaryColor: c('tip-bg'), primaryTextColor: c('fg'), primaryBorderColor: c('accent'),
          secondaryColor: c('bg-soft'), secondaryTextColor: c('fg'), secondaryBorderColor: c('line'),
          tertiaryColor: c('bg-soft'), tertiaryTextColor: c('fg'), tertiaryBorderColor: c('line'),
          lineColor: c('muted'), textColor: c('fg'), edgeLabelBackground: c('bg'),
          noteBkgColor: c('warning-bg'), noteTextColor: c('fg'), noteBorderColor: c('warning'),
          actorBkg: c('tip-bg'), actorBorder: c('accent'), actorTextColor: c('fg'), signalColor: c('muted'), signalTextColor: c('fg'),
        },
        flowchart: { ...natural, nodeSpacing: 32, rankSpacing: 34, padding: 10, subGraphTitleMargin: { top: 4, bottom: 10 } }, sequence: { ...natural, mirrorActors: false, ...(small && { width: 110, actorMargin: 14 }) }, er: natural, state: natural, class: natural,
      });
    };
    setup();
    const drawn = [];
    for (const code of diagrams) {
      const source = code.textContent;
      try {
        await mermaid.parse(source);
      } catch (e) {
        // 문법 오류: 원본 코드를 그대로 두고 사유만 붙인다(쓰는 사람이 고칠 수 있게)
        const error = document.createElement('p');
        error.className = 'diagram-error';
        const lines = String(e.message || e).split('\n');
        error.textContent = '다이어그램 문법 오류: ' + [...new Set([lines[0], lines.at(-1)])].join(' ');
        code.parentElement.after(error);
        continue;
      }
      const figure = document.createElement('figure');
      figure.className = 'diagram';
      const div = document.createElement('div');
      div.className = 'mermaid';
      const bar = document.createElement('figcaption');
      bar.append(Object.assign(document.createElement('span'), { textContent: '그림' }), zoomButton(figure));
      // 화면보다 긴 그림은 윗부분만 보이고 펼칠 수 있다
      const more = document.createElement('button');
      more.type = 'button';
      more.className = 'diagram-more';
      more.textContent = '그림 펼치기';
      more.addEventListener('click', () => { more.textContent = figure.classList.toggle('open') ? '그림 접기' : '그림 펼치기'; });
      figure.append(bar, div, more);
      code.parentElement.replaceWith(figure);
      drawn.push([div, source]);
    }
    const draw = async (div, source) => {
      div.removeAttribute('data-processed');
      div.textContent = source;
      await mermaid.run({ nodes: [div] });
      // 그룹 제목을 화살표보다 위에 둔다(선이 글자를 지나가지 않게)
      for (const label of div.querySelectorAll('.cluster-label')) label.closest('.root')?.append(label);
      return svgWidth(div);
    };
    const drawAll = async () => {
      for (const [div, source] of drawn) {
        const width = await draw(div, source);
        // 본문 폭에 넣으면 글자가 너무 작아지는 가로 흐름도는 세로로 바꿔 그린다
        const vertical = source.replace(/^(\s*(?:flowchart|graph)\s+)(?:LR|RL)\b/, '$1TD');
        if (width * MIN_SCALE > div.clientWidth && vertical !== source && (await draw(div, vertical)) >= width) await draw(div, source);
        // 화면보다 긴 세로 흐름도는 가로로 그려서 글자를 읽을 수 있게 들어갈 때만 가로로 둔다
        const svg = div.querySelector('svg');
        const flat = source.replace(/^(\s*(?:flowchart|graph)\s+)(?:TD|TB)\b/, '$1LR');
        if (!small && flat !== source && svg.viewBox.baseVal.height * MIN_SCALE > innerHeight * 0.7 && (await draw(div, flat)) * MIN_SCALE > div.clientWidth) await draw(div, source);
        fit(div);
      }
    };
    await drawAll();
    addEventListener('themechange', () => { setup(); drawAll(); }); // 밝기를 바꾸면 그림 색도 다시 그린다
  }
}

// node 안에서 pattern에 맞는 32자 이하 낱말을 줄바꿈되지 않는 span으로 감싼다(글자는 그대로라 복사해도 같다)
function keepWords(node, pattern) {
  const text = node.textContent;
  const parts = [];
  let last = 0;
  for (const m of text.matchAll(pattern)) {
    if (m[0].length > 32 || !m[0].includes('-')) continue;
    parts.push(text.slice(last, m.index), Object.assign(document.createElement('span'), { className: 'keep', textContent: m[0] }));
    last = m.index + m[0].length;
  }
  if (!parts.length) return;
  parts.push(text.slice(last));
  if (node.nodeType === Node.TEXT_NODE) node.replaceWith(...parts);
  else node.replaceChildren(...parts);
}

// 그림은 본문 폭과 화면 높이에 맞춰 줄이되, 글자를 읽을 수 있는 이 배율 아래로는 줄이지 않고 가로 스크롤한다
const small = matchMedia('(max-width: 600px)').matches;
const MIN_SCALE = small ? 0.65 : 0.75;
const svgWidth = (box) => box.querySelector('svg')?.viewBox.baseVal.width ?? 0;
function fit(box) {
  const svg = box.querySelector('svg');
  if (!svg || !svgWidth(box)) return;
  const { width, height } = svg.viewBox.baseVal;
  const style = getComputedStyle(box);
  const room = box.clientWidth - parseFloat(style.paddingLeft) - parseFloat(style.paddingRight);
  svg.removeAttribute('height');
  svg.style.maxWidth = 'none';
  svg.style.height = 'auto';
  svg.style.width = width * Math.max(MIN_SCALE, Math.min(1, room / width, Math.max(0.85, 760 / height))) + 'px';
  box.parentElement.classList.toggle('tall', parseFloat(svg.style.width) * height / width > Math.max(640, innerHeight * 0.85));
}

// 화면 가득 보는 버튼(네이티브 <dialog>). 너비에 맞춰 열고, 전체 맞춤·확대·축소와 끌기로 살펴본다.
function zoomButton(figure) {
  const make = (text, label, onClick) => {
    const b = document.createElement('button');
    b.type = 'button';
    b.className = 'copy-btn';
    b.textContent = text;
    if (label) b.setAttribute('aria-label', label);
    b.addEventListener('click', onClick);
    return b;
  };
  return make('크게 보기', '', () => {
    const svg = figure.querySelector('svg');
    if (!svg) return;
    const home = svg.parentElement;
    const before = svg.style.width;
    const { width, height } = svg.viewBox.baseVal;
    const dialog = document.createElement('dialog');
    dialog.className = 'diagram-dialog';
    const view = document.createElement('div');
    view.className = 'diagram-scroll mermaid';
    view.tabIndex = 0;
    view.append(svg); // 복제하지 않고 옮겼다가 되돌린다(SVG 안 id가 겹치지 않게)
    let scale = 1;
    const zoom = (next) => {
      // 지금 보던 가운데를 그대로 두고 배율만 바꾼다
      const x = (view.scrollLeft + view.clientWidth / 2) / view.scrollWidth;
      const y = (view.scrollTop + view.clientHeight / 2) / view.scrollHeight;
      scale = Math.min(4, Math.max(0.2, next));
      svg.style.width = width * scale + 'px';
      view.scrollLeft = x * view.scrollWidth - view.clientWidth / 2;
      view.scrollTop = y * view.scrollHeight - view.clientHeight / 2;
    };
    const bar = document.createElement('div');
    bar.className = 'diagram-bar';
    const whole = () => Math.min((view.clientWidth - 24) / width, (view.clientHeight - 24) / height);
    bar.append(make('전체 맞춤', '', () => zoom(whole())), make('−', '축소', () => zoom(scale / 1.4)), make('+', '확대', () => zoom(scale * 1.4)), make('닫기', '', () => dialog.close()));
    dialog.append(bar, view);
    dialog.addEventListener('click', (e) => e.target === dialog && dialog.close()); // 바깥 클릭
    dialog.addEventListener('close', () => { svg.style.width = before; home.append(svg); dialog.remove(); });
    // 마우스로 끌어서 이동(터치는 기본 스크롤)
    view.addEventListener('pointerdown', (e) => {
      if (e.pointerType !== 'mouse') return;
      view.setPointerCapture(e.pointerId);
      const move = (m) => view.scrollBy(-m.movementX, -m.movementY);
      view.addEventListener('pointermove', move);
      view.addEventListener('lostpointercapture', () => view.removeEventListener('pointermove', move), { once: true });
    });
    document.body.append(dialog);
    dialog.showModal();
    // 본문보다 작아지지 않게 너비에 맞춰 연다. 긴 그림은 위에서부터 내려 읽는다
    zoom(Math.max(whole(), Math.min(1.3, (view.clientWidth - 24) / width)));
    view.scrollTop = 0;
  });
}

// ④ h2·h3로 목차 만들기. 넓은 화면은 오른쪽 고정, 좁은 화면은 본문 앞 접이식
function buildToc(root) {
  const toc = document.getElementById('toc');
  const headings = [...root.querySelectorAll('h2[id], h3[id]')];
  if (!toc || headings.length < 2) return;
  const links = () => headings.map((h) => {
    const a = document.createElement('a');
    a.href = '#' + encodeURIComponent(h.id);
    a.textContent = h.textContent;
    a.className = h.tagName.toLowerCase();
    return a;
  });
  const title = document.createElement('div');
  title.className = 'toc-title';
  title.textContent = '목차';
  const wide = links();
  toc.append(title, ...wide);

  const fold = document.createElement('details');
  fold.className = 'toc-fold';
  const summary = document.createElement('summary');
  const here = document.createElement('span'); // 지금 읽는 소제목. 스크롤하면 위에 붙어 따라온다
  summary.append('목차', here);
  const list = document.createElement('div'); // 본문을 밀지 않고 위에 겹쳐 연다
  list.append(...links());
  fold.append(summary, list);
  let openedAt = 0;
  summary.addEventListener('click', () => { openedAt = scrollY; }); // toggle 이벤트는 늦게 와서 그사이 스크롤에 닫힌다
  addEventListener('scroll', () => { if (fold.open && Math.abs(scrollY - openedAt) > 120) fold.open = false; }, { passive: true });
  fold.addEventListener('click', (e) => { if (e.target.closest('a')) fold.open = false; });
  root.before(fold);

  // 지금 읽는 소제목 표시
  const mark = () => {
    let now = 0;
    headings.forEach((h, i) => { if (h.getBoundingClientRect().top < 160) now = i; });
    if (innerHeight + scrollY >= document.documentElement.scrollHeight - 2) now = headings.length - 1;
    here.textContent = headings[0].getBoundingClientRect().top < 160 ? headings[now].textContent : '';
    wide.forEach((a, i) => {
      if (i === now) a.setAttribute('aria-current', 'true');
      else a.removeAttribute('aria-current');
    });
  };
  addEventListener('scroll', mark, { passive: true });
  mark();
}

// ⑤ 좁은 화면 메뉴 버튼 (CSP가 인라인 onclick을 막으므로 여기서 연결)
// ☰: 좁은 화면은 사이드바를 덮어 열고, 넓은 화면은 접고 펴며 상태를 기억한다
const menu = document.querySelector('.menu');
const narrow = matchMedia('(max-width: 860px)');
const menuState = () => menu?.setAttribute('aria-expanded',
  narrow.matches ? document.body.classList.contains('side-open') : !document.documentElement.classList.contains('side-closed'));
menu?.addEventListener('click', () => {
  if (narrow.matches) document.body.classList.toggle('side-open');
  else {
    const closed = document.documentElement.classList.toggle('side-closed');
    try { localStorage.setItem('side', closed ? 'closed' : 'open'); } catch {}
  }
  menuState();
});
addEventListener('keydown', (e) => {
  if (e.key !== 'Escape' || !document.body.classList.contains('side-open')) return;
  document.body.classList.remove('side-open');
  menuState();
  menu.focus();
});
narrow.addEventListener('change', menuState);
menuState();

// 밝기 버튼: 고른 값을 기억한다. 누르지 않으면 OS 설정을 따른다.
document.querySelector('.theme')?.addEventListener('click', () => {
  const next = isDark() ? 'light' : 'dark';
  document.documentElement.dataset.theme = next;
  try { localStorage.setItem('theme', next); } catch {}
  dispatchEvent(new Event('themechange'));
});

// ⑥ 노트가 많아도 지금 보는 노트가 사이드바 가운데 보이게(사이드바만 스크롤, 페이지는 그대로)
const side = document.querySelector('.side');
const current = side?.querySelector('a.on');
if (current) side.scrollTop = current.offsetTop - side.clientHeight / 2;

const article = document.querySelector('article .markdown');
if (article) {
  buildToc(article);
  await enhance(article);
}

