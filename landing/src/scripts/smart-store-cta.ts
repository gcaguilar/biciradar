const ua = navigator.userAgent || '';
const isIpadOs = /Macintosh/.test(ua) && navigator.maxTouchPoints > 1;
const os = /android/i.test(ua) ? 'android' : /iPhone|iPad|iPod/.test(ua) || isIpadOs ? 'ios' : 'other';
document.documentElement.dataset.os = os;

const updateSmartCtas = () => {
  if (os === 'other') return;
  document.querySelectorAll<HTMLAnchorElement>('[data-smart-store-cta]').forEach((link) => {
    const href = os === 'ios' ? link.dataset.iosHref : link.dataset.androidHref;
    if (!href) return;
    link.setAttribute('href', href);
    link.setAttribute('target', '_blank');
    link.setAttribute('rel', 'noopener noreferrer');
    link.dataset.trackEvent = 'store_download_click';
    delete link.dataset.trackCtaId;
    link.dataset.trackStore = os === 'ios' ? 'app_store' : 'play_store';
  });
};

if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', updateSmartCtas, { once: true });
} else {
  updateSmartCtas();
}
