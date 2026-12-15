const bar = document.querySelector('[data-sticky-bar]');
const watched = [
  document.querySelector('[data-hero-cta]'),
  document.querySelector('[data-final-cta]'),
].filter(Boolean);

if (!bar || watched.length === 0 || !('IntersectionObserver' in window)) {
  bar?.setAttribute('data-hidden', 'false');
} else {
  const visible = new Set<Element>();
  const sync = () => bar.setAttribute('data-hidden', visible.size > 0 ? 'true' : 'false');
  const observer = new IntersectionObserver((entries) => {
    for (const entry of entries) {
      if (entry.isIntersecting) visible.add(entry.target);
      else visible.delete(entry.target);
    }
    sync();
  });
  watched.forEach((el) => observer.observe(el));
  sync();
}
