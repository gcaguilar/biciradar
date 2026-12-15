const redirectTo = document.documentElement.dataset.redirect;
if (redirectTo) {
  window.location.replace(redirectTo);
}
