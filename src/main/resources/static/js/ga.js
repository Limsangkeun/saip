// GA4 초기화. CSP가 인라인 스크립트를 막으므로 Google 안내의 인라인 코드를 파일로 옮겼다. 측정 ID는 data-id로 받는다.
window.dataLayer = window.dataLayer || [];
function gtag() { dataLayer.push(arguments); }
gtag('js', new Date());
gtag('config', document.currentScript.dataset.id);
