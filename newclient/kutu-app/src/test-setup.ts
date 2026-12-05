// Recent Node.js versions expose an experimental global `localStorage` that has
// no methods unless started with `--localstorage-file`. This also leaks into the
// jsdom window used by Vitest, so ensure the tests always get a working storage.
class MemoryStorage implements Storage {
  private readonly data = new Map<string, string>();

  get length(): number {
    return this.data.size;
  }

  clear(): void {
    this.data.clear();
  }

  getItem(key: string): string | null {
    return this.data.has(key) ? this.data.get(key)! : null;
  }

  key(index: number): string | null {
    return Array.from(this.data.keys())[index] ?? null;
  }

  removeItem(key: string): void {
    this.data.delete(key);
  }

  setItem(key: string, value: string): void {
    this.data.set(key, String(value));
  }
}

const windowStorage = typeof window !== 'undefined' ? (window as any).localStorage : undefined;
const storage: Storage =
  typeof windowStorage?.getItem === 'function' ? windowStorage : new MemoryStorage();

for (const target of [globalThis, typeof window !== 'undefined' ? window : undefined]) {
  if (target && typeof (target as any).localStorage?.getItem !== 'function') {
    Object.defineProperty(target, 'localStorage', {
      value: storage,
      configurable: true,
      writable: true
    });
  }
}
