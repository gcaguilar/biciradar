const emailButtons = document.querySelectorAll<HTMLButtonElement>(
  '[data-email-user][data-email-domain]',
);

for (const button of emailButtons) {
  const user = button.dataset.emailUser || '';
  const domain = button.dataset.emailDomain || '';
  if (!user || !domain) continue;

  const address = `${user}@${domain}`;
  button.textContent = address;
  button.setAttribute('aria-label', `Enviar correo a ${address}`);

  button.addEventListener('click', () => {
    const subject = button.dataset.emailSubject || '';
    const query = subject ? `?subject=${encodeURIComponent(subject)}` : '';
    window.location.href = `mailto:${address}${query}`;
  });
}
