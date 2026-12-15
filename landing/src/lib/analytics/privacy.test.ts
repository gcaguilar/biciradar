import { afterEach, describe, expect, it, vi } from 'vitest';
import { sanitizeCaptureResult, sanitizeUrl } from './client';

function installConsent(value: string | null) {
  vi.stubGlobal('window', {
    localStorage: {
      getItem: () => value,
    },
  });
}

describe('analytics privacy barrier', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('strips query strings, fragments and userinfo from URLs', () => {
    expect(
      sanitizeUrl('https://biciradar.es/en/madrid-bicimad/?utm_source=x&email=a%40b.com#top'),
    ).toBe('https://biciradar.es/en/madrid-bicimad/');
    expect(sanitizeUrl('/ciudad/?q=secreto#hash')).toBe('/ciudad/');
  });

  it('drops queued events when consent is missing, denied or revoked', () => {
    installConsent('denied');
    expect(
      sanitizeCaptureResult({ event: 'page_view', properties: { token: 'phc_test' } } as never),
    ).toBeNull();
    installConsent(null);
    expect(
      sanitizeCaptureResult({ event: 'page_view', properties: { token: 'phc_test' } } as never),
    ).toBeNull();
  });

  it('keeps the project token but strips person data, secrets and URL params', () => {
    installConsent('granted');

    const event = {
      event: 'page_view',
      properties: {
        token: 'phc_project_key',
        locale: 'es',
        page_kind: 'home',
        route_key: 'home',
        $current_url: 'https://biciradar.es/?q=persona%40correo.com&token=abc#hash',
        $referrer: 'https://example.org/buscar?query=privado',
        $pathname: '/madrid/?x=1',
        $raw_user_agent: 'Mozilla/5.0 fingerprint',
        $session_entry_url: 'https://biciradar.es/?utm_source=campaign',
        $session_entry_utm_source: 'campaign',
        email: 'persona@example.com',
        name: 'Persona Example',
        phone: '600000000',
        query: 'texto libre',
        search: 'texto libre',
        api_key: 'sk_secret',
        password: 'hunter2',
        $ip: '203.0.113.4',
        nested: {
          email: 'otra@example.com',
          url: 'https://example.com/ruta?x=1',
          safe: 'aggregate_value',
        },
      },
      $set: { email: 'persona@example.com' },
      $set_once: { phone: '600000000' },
    };

    const result = sanitizeCaptureResult(event as never) as {
      properties: Record<string, unknown>;
      $set?: unknown;
      $set_once?: unknown;
    };

    expect(result).not.toBeNull();
    const properties = result.properties;
    expect(properties.token).toBe('phc_project_key');
    expect(properties.locale).toBe('es');
    expect(properties.$current_url).toBe('https://biciradar.es/');
    expect(properties.$referrer).toBe('https://example.org/buscar');
    expect(properties.$pathname).toBe('/madrid/');
    for (const key of [
      'email',
      'name',
      'phone',
      'query',
      'search',
      'api_key',
      'password',
      '$ip',
      '$raw_user_agent',
      '$session_entry_url',
      '$session_entry_utm_source',
    ]) {
      expect(properties[key], `before_send leaked ${key}`).toBeUndefined();
    }
    expect(result.$set).toBeUndefined();
    expect(result.$set_once).toBeUndefined();

    const nested = properties.nested as Record<string, unknown>;
    expect(nested.safe).toBe('aggregate_value');
    expect(nested.email).toBeUndefined();
    expect(nested.url).toBe('https://example.com/ruta');

    const serialized = JSON.stringify(result);
    for (const leak of [
      'persona@example.com',
      'otra@example.com',
      'sk_secret',
      'hunter2',
      '600000000',
      '203.0.113.4',
      '?q=',
      '?query=',
      '?x=1',
    ]) {
      expect(serialized, `before_send leaked ${leak}`).not.toContain(leak);
    }
  });
});
