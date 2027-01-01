// 그리기 전에 적용한다(깜빡임 방지): 접어 둔 사이드바, 직접 고른 밝기. 버튼 처리는 site.js.
try { if (localStorage.getItem('side') === 'closed') document.documentElement.classList.add('side-closed');
  // 태블릿 폭의 글 화면은 본문이 좁아지지 않게 접은 채로 시작한다(직접 편 적이 있으면 그대로)
  else if (!localStorage.getItem('side') && location.pathname.startsWith('/notes/') && matchMedia('(min-width: 861px) and (max-width: 1023px)').matches) document.documentElement.classList.add('side-closed');
} catch {}
try { const t = localStorage.getItem('theme'); if (t === 'dark' || t === 'light') document.documentElement.dataset.theme = t; } catch {}
