// 그리기 전에 적용한다(깜빡임 방지): 접어 둔 사이드바, 직접 고른 밝기. 버튼 처리는 site.js.
try { if (localStorage.getItem('side') === 'closed') document.documentElement.classList.add('side-closed'); } catch {}
try { const t = localStorage.getItem('theme'); if (t === 'dark' || t === 'light') document.documentElement.dataset.theme = t; } catch {}
