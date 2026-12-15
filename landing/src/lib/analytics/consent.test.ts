import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  ANALYTICS_CONSENT_EVENT,
  ANALYTICS_CONSENT_STORAGE_KEY,
  openAnalyticsPreferences,
  parseAnalyticsConsent,
  readAnalyticsConsent,
  subscribeToAnalyticsConsent,
  subscribeToAnalyticsPreferences,
  writeAnalyticsConsent,
} from './consent';

class MemoryStorage {
  private values = new Map<string, string>();

  get length() {
    return this.values.size;
  }

  getItem(key: string) {
    return this.values.get(key) ?? null;
  }

  setItem(key: string, value: string) {
    this.values.set(key, value);
  }

  removeItem(key: string) {
    this.values.delete(key);
  }

  key(index: number) {
    return Array.from(this.values.keys())[index] ?? null;
  }

  clear() {
    this.values.clear();
  }
}

function installWindow() {
  const listeners = new Map<string, Set<EventListener>>();
  const storage = new MemoryStorage();
  const fakeWindow = {
    localStorage: storage,
    addEventListener(type: string, listener: EventListener) {
      const set = listeners.get(type) ?? new Set();
      set.add(listener);
      listeners.set(type, set);
    },
    removeEventListener(type: string, listener: EventListener) {
      listeners.get(type)?.delete(listener);
    },
    dispatchEvent(event: Event) {
      for (const listener of listeners.get(event.type) ?? []) {
        listener(event);
      }
      return true;
    },
  };
  vi.stubGlobal('window', fakeWindow);
  return { storage, fakeWindow };
}

describe('analytics consent', () => {
  beforeEach(() => {
    installWindow();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('treats unknown and malformed values as no decision', () => {
    expect(parseAnalyticsConsent(null)).toBe('unknown');
    expect(parseAnalyticsConsent('yes')).toBe('unknown');
    expect(readAnalyticsConsent()).toBe('unknown');
  });

  it('persists a choice and notifies subscribers', () => {
    const { storage } = installWindow();
    const listener = vi.fn();
    const unsubscribe = subscribeToAnalyticsConsent(listener);

    writeAnalyticsConsent('granted');

    expect(storage.getItem(ANALYTICS_CONSENT_STORAGE_KEY)).toBe('granted');
    expect(readAnalyticsConsent()).toBe('granted');
    expect(listener).toHaveBeenCalledWith('granted');
    unsubscribe();
  });

  it('emits a namespaced consent-change event', () => {
    const listener = vi.fn();
    window.addEventListener(ANALYTICS_CONSENT_EVENT, listener);

    writeAnalyticsConsent('denied');

    expect(listener).toHaveBeenCalledTimes(1);
    window.removeEventListener(ANALYTICS_CONSENT_EVENT, listener);
  });

  it('reacts to consent changes made in another tab', () => {
    const listener = vi.fn();
    const unsubscribe = subscribeToAnalyticsConsent(listener);

    window.dispatchEvent(
      Object.assign(new Event('storage'), {
        key: ANALYTICS_CONSENT_STORAGE_KEY,
        newValue: 'denied',
      }),
    );

    expect(listener).toHaveBeenCalledWith('denied');
    unsubscribe();
  });

  it('supports opening preferences from the footer', () => {
    const listener = vi.fn();
    const unsubscribe = subscribeToAnalyticsPreferences(listener);

    openAnalyticsPreferences();

    expect(listener).toHaveBeenCalledTimes(1);
    unsubscribe();
  });
});
