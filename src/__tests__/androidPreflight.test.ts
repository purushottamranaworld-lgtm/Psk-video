import path from 'node:path';
import {describe, expect, it} from 'vitest';
import {verifyAndroidProject} from '../../scripts/verify-android.mjs';

describe('Android project static preflight guards', () => {
  it('passes all Kotlin, Media3 @OptIn, Locale, Manifest, Resource, and ProGuard checks', () => {
    const rootDir = path.resolve(import.meta.dirname, '..', '..');
    const result = verifyAndroidProject(rootDir);
    expect(result.kotlinFileCount).toBeGreaterThanOrEqual(45);
    expect(result.failures).toEqual([]);
    expect(result.ok).toBe(true);
  });
});
