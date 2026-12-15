import {
  openAnalyticsPreferences,
  readAnalyticsConsent,
  subscribeToAnalyticsConsent,
  subscribeToAnalyticsPreferences,
  writeAnalyticsConsent,
  type AnalyticsConsent,
  type AnalyticsConsentChoice,
} from '../lib/analytics/consent';

function initConsentUi(): void {
  const banner = document.querySelector<HTMLElement>('[data-analytics-banner]');
  const dialog = document.querySelector<HTMLElement>('[data-analytics-dialog]');

  if (!banner || !dialog) {
    return;
  }

  let dialogOpen = false;

  const sync = () => {
    const consent: AnalyticsConsent = readAnalyticsConsent();
    banner.hidden = consent !== 'unknown' || dialogOpen;
    dialog.hidden = !dialogOpen;

    const grantedStatus = dialog.querySelector<HTMLElement>('[data-analytics-status-granted]');
    const deniedStatus = dialog.querySelector<HTMLElement>('[data-analytics-status-disabled]');
    const acceptActions = dialog.querySelectorAll<HTMLElement>('[data-analytics-action="accept"]');
    const revokeActions = dialog.querySelectorAll<HTMLElement>('[data-analytics-action="revoke"]');
    const rejectActions = dialog.querySelectorAll<HTMLElement>('[data-analytics-action="reject"]');

    if (grantedStatus) grantedStatus.hidden = consent !== 'granted';
    if (deniedStatus) deniedStatus.hidden = consent === 'granted';
    acceptActions.forEach((action) => {
      action.hidden = consent === 'granted';
    });
    rejectActions.forEach((action) => {
      action.hidden = consent === 'granted';
    });
    revokeActions.forEach((action) => {
      action.hidden = consent !== 'granted';
    });
  };

  const openDialog = () => {
    dialogOpen = true;
    sync();
    const focusTarget = dialog.querySelector<HTMLElement>('button:not([hidden])');
    focusTarget?.focus();
  };

  const closeDialog = () => {
    dialogOpen = false;
    sync();
  };

  const choose = (choice: AnalyticsConsentChoice) => {
    writeAnalyticsConsent(choice);
    dialogOpen = false;
    sync();
  };

  banner.addEventListener('click', (event) => {
    const target = event.target instanceof Element ? event.target.closest<HTMLElement>('[data-analytics-action]') : null;
    if (!target) return;
    const action = target.dataset.analyticsAction;
    if (action === 'accept') choose('granted');
    else if (action === 'reject') choose('denied');
    else if (action === 'open') openDialog();
  });

  dialog.addEventListener('click', (event) => {
    const target = event.target instanceof Element ? event.target.closest<HTMLElement>('[data-analytics-action]') : null;
    if (!target) return;
    const action = target.dataset.analyticsAction;
    if (action === 'accept') choose('granted');
    else if (action === 'reject') choose('denied');
    else if (action === 'revoke') choose('denied');
    else if (action === 'close') closeDialog();
  });

  document.addEventListener('click', (event) => {
    const target = event.target instanceof Element ? event.target.closest<HTMLElement>('[data-analytics-preferences]') : null;
    if (!target) return;
    event.preventDefault();
    openAnalyticsPreferences();
  });

  document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape' && dialogOpen) {
      closeDialog();
    }
  });

  dialog.addEventListener('click', (event) => {
    if (event.target === dialog) {
      closeDialog();
    }
  });

  subscribeToAnalyticsConsent(() => sync());
  subscribeToAnalyticsPreferences(() => openDialog());

  sync();
}

if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', initConsentUi, { once: true });
} else {
  initConsentUi();
}
