// 노트 본문 꾸미기: 복사 버튼, Mermaid, 코드 색상, 목차
const LANGS = { js: 'JavaScript', javascript: 'JavaScript', ts: 'TypeScript', typescript: 'TypeScript', java: 'Java', python: 'Python', py: 'Python', sql: 'SQL', bash: 'Shell', sh: 'Shell', shell: 'Shell', powershell: 'PowerShell', yaml: 'YAML', yml: 'YAML', json: 'JSON', html: 'HTML', css: 'CSS', xml: 'XML', dockerfile: 'Dockerfile', text: '', plaintext: '' };
const diagramSource = new WeakMap();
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
    bar.append(Object.assign(document.createElement('span'), { textContent: LANGS[lang] ?? lang }));
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'copy-btn';
    button.textContent = '복사';
    button.addEventListener('click', async () => {
      await navigator.clipboard.writeText(code.textContent);
      button.textContent = '복사됨';
      setTimeout(() => (button.textContent = '복사'), 1500);
    });
    bar.append(button);
    pre.replaceWith(figure);
    pre.tabIndex = 0; // 넘치는 코드를 키보드로도 가로 스크롤
    figure.append(bar, pre);
  }

  // 넓은 표는 표만 가로로 스크롤한다
  for (const table of root.querySelectorAll('table')) {
    const box = document.createElement('div');
    box.className = 'table-box';
    table.replaceWith(box);
    box.append(table);
  }

  // ② 코드 블록 색상
  if (window.hljs) {
    for (const code of root.querySelectorAll('pre > code:not(.language-mermaid)')) window.hljs.highlightElement(code);
  }

  // ③ Mermaid 블록을 그림으로 (있을 때만 라이브러리를 불러온다)
  const diagrams = [...root.querySelectorAll('pre > code.language-mermaid')];
  if (diagrams.length) {
    // 12.x: ELK 배치(선이 덜 엉킴)와 redux 테마가 기본. strict라 click·HTML 라벨 스크립트는 막힌다.
    const { default: mermaid } = await import('https://cdn.jsdelivr.net/npm/mermaid@12.1.0/dist/mermaid.esm.min.mjs');
    // 넓은 그림을 본문 폭으로 줄이면 글자를 못 읽는다. 원래 크기로 그리고 넘치면 가로 스크롤(.diagram)
    const natural = { useMaxWidth: false };
    const setup = () => mermaid.initialize({
      startOnLoad: false, theme: isDark() ? 'redux-dark' : 'redux-color', securityLevel: 'strict',
      fontFamily: getComputedStyle(document.body).fontFamily,
      flowchart: natural, sequence: natural, er: natural, state: natural, class: natural,
    });
    setup();
    const nodes = [];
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
      div.textContent = source;
      diagramSource.set(div, source);
      figure.append(div, zoomButton(figure));
      code.parentElement.replaceWith(figure);
      nodes.push(div);
    }
    if (nodes.length) await mermaid.run({ nodes });
    // 밝기를 바꾸면 그림 색도 다시 그린다
    const sources = nodes.map((n) => [n, diagramSource.get(n)]);
    addEventListener('themechange', async () => {
      setup();
      for (const [node, source] of sources) {
        node.removeAttribute('data-processed');
        node.textContent = source;
      }
      await mermaid.run({ nodes });
    });
  }
}

// 넓은 그림은 본문 폭에 맞춰 글자가 작아지므로, 화면 가득 다시 보는 버튼을 단다(네이티브 <dialog>)
function zoomButton(figure) {
  const button = document.createElement('button');
  button.type = 'button';
  button.className = 'copy-btn';
  button.textContent = '크게 보기';
  button.addEventListener('click', () => {
    const svg = figure.querySelector('svg');
    if (!svg) return;
    const home = svg.parentElement;
    const dialog = document.createElement('dialog');
    dialog.className = 'diagram-dialog';
    const close = document.createElement('button');
    close.type = 'button';
    close.className = 'copy-btn';
    close.textContent = '닫기';
    close.addEventListener('click', () => dialog.close());
    dialog.addEventListener('click', (e) => e.target === dialog && dialog.close()); // 바깥 클릭
    // 복제하지 않고 옮겼다가 되돌린다(SVG 안 id가 겹치지 않게)
    dialog.addEventListener('close', () => { home.append(svg); dialog.remove(); });
    dialog.append(close, svg);
    document.body.append(dialog);
    dialog.showModal();
  });
  return button;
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
  summary.textContent = '목차';
  fold.append(summary, ...links());
  fold.addEventListener('click', (e) => { if (e.target.closest('a')) fold.open = false; });
  root.before(fold);

  // 지금 읽는 소제목 표시
  const mark = () => {
    let now = 0;
    headings.forEach((h, i) => { if (h.getBoundingClientRect().top < 160) now = i; });
    if (innerHeight + scrollY >= document.documentElement.scrollHeight - 2) now = headings.length - 1;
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
document.querySelector('.menu')?.addEventListener('click', () => {
  if (matchMedia('(max-width: 768px)').matches) return document.body.classList.toggle('side-open');
  const closed = document.documentElement.classList.toggle('side-closed');
  try { localStorage.setItem('side', closed ? 'closed' : 'open'); } catch {}
});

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

